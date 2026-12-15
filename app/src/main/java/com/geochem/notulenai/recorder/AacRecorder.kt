package com.geochem.notulenai.recorder

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.concurrent.thread

/**
 * Merekam mikrofon sebagai PCM (AudioRecord) lalu mengodekannya ke AAC (ADTS) dengan MediaCodec.
 * PCM-nya juga diberikan ke [onPcm] tiap 100 ms untuk meter suara dan teks langsung.
 * Format ADTS tetap bisa diputar walau rekaman terhenti mendadak.
 */
class AacRecorder(
    private val file: File,
    private val onPcm: (pcm: ByteArray, length: Int) -> Unit,
    private val onError: (String) -> Unit,
) {
    companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK_BYTES = SAMPLE_RATE * 2 / 10 // 100 ms PCM 16-bit mono
        private const val BIT_RATE = 32_000           // ±14 MB per jam
        private const val FREQ_INDEX = 8              // 16 kHz di tabel ADTS
    }

    @Volatile var paused = false
    @Volatile private var running = false
    /** Jumlah sampel yang sudah direkam (dipakai untuk menghitung durasi). */
    @Volatile var samples = 0L
        private set

    private var worker: Thread? = null

    @SuppressLint("MissingPermission") // izin mikrofon dicek sebelum layanan dimulai
    fun start() {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, CHUNK_BYTES * 8)
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException("Mikrofon tidak bisa dibuka. Mungkin sedang dipakai aplikasi lain.")
        }
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK_BYTES * 4)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val out = BufferedOutputStream(FileOutputStream(file), 64 * 1024)

        running = true
        record.startRecording()
        worker = thread(name = "notulen-rekam", priority = Thread.MAX_PRIORITY) {
            loop(record, codec, out)
        }
    }

    /** Hentikan dan tunggu sampai file selesai ditulis. */
    fun stop() {
        running = false
        worker?.join(5_000)
        worker = null
    }

    private fun loop(record: AudioRecord, codec: MediaCodec, out: BufferedOutputStream) {
        val buf = ByteArray(CHUNK_BYTES)
        val info = MediaCodec.BufferInfo()
        val frame = ByteArray(8192)
        var queuedSamples = 0L
        var recording = true
        var lastFlush = System.currentTimeMillis()
        try {
            while (running) {
                if (paused) {
                    if (recording) {
                        record.stop()
                        recording = false
                    }
                    Thread.sleep(50)
                    continue
                } else if (!recording) {
                    record.startRecording()
                    recording = true
                }
                var filled = 0
                while (filled < buf.size && running && !paused) {
                    val n = record.read(buf, filled, buf.size - filled)
                    if (n < 0) throw IllegalStateException("Mikrofon berhenti memberi suara (kode $n).")
                    filled += n
                }
                if (filled == 0) continue

                // Kirim PCM ke encoder AAC
                var offset = 0
                while (offset < filled) {
                    val idx = codec.dequeueInputBuffer(10_000)
                    if (idx < 0) {
                        drain(codec, info, out, frame, false)
                        continue
                    }
                    val inBuf = codec.getInputBuffer(idx)!!
                    inBuf.clear()
                    val n = minOf(inBuf.remaining(), filled - offset)
                    inBuf.put(buf, offset, n)
                    val pts = queuedSamples * 1_000_000L / SAMPLE_RATE
                    codec.queueInputBuffer(idx, 0, n, pts, 0)
                    queuedSamples += n / 2
                    offset += n
                }
                drain(codec, info, out, frame, false)
                samples += filled / 2
                onPcm(buf, filled)

                val now = System.currentTimeMillis()
                if (now - lastFlush > 1_000) {
                    out.flush()
                    lastFlush = now
                }
            }
            // Akhiri aliran encoder
            val idx = codec.dequeueInputBuffer(100_000)
            if (idx >= 0) codec.queueInputBuffer(idx, 0, 0, queuedSamples * 1_000_000L / SAMPLE_RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            drain(codec, info, out, frame, true)
        } catch (e: Exception) {
            onError(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { if (recording) record.stop() }
            record.release()
            runCatching { codec.stop() }
            codec.release()
            runCatching { out.flush() }
            runCatching { out.close() }
        }
    }

    private fun drain(codec: MediaCodec, info: MediaCodec.BufferInfo, out: BufferedOutputStream, frame: ByteArray, eos: Boolean) {
        var tries = 0
        while (true) {
            val idx = codec.dequeueOutputBuffer(info, if (eos) 10_000 else 0)
            when {
                idx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!eos || ++tries > 50) return
                }
                idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {}
                idx >= 0 -> {
                    val ob = codec.getOutputBuffer(idx)!!
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (!isConfig && info.size > 0) {
                        val size = info.size
                        out.write(adtsHeader(size + 7))
                        ob.position(info.offset)
                        ob.limit(info.offset + size)
                        val data = if (size <= frame.size) frame else ByteArray(size)
                        ob.get(data, 0, size)
                        out.write(data, 0, size)
                    }
                    codec.releaseOutputBuffer(idx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    private fun adtsHeader(packetLen: Int): ByteArray {
        val profile = 2 // AAC LC
        val chan = 1
        return byteArrayOf(
            0xFF.toByte(),
            0xF1.toByte(),
            (((profile - 1) shl 6) + (FREQ_INDEX shl 2) + (chan shr 2)).toByte(),
            (((chan and 3) shl 6) + (packetLen shr 11)).toByte(),
            ((packetLen and 0x7FF) shr 3).toByte(),
            (((packetLen and 7) shl 5) + 0x1F).toByte(),
            0xFC.toByte(),
        )
    }
}
