package com.geochem.notulenai.recorder

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import com.geochem.notulenai.core.Level
import com.geochem.notulenai.core.LevelAnalyzer
import com.geochem.notulenai.core.measurePcm16
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Rekam singkat untuk uji mikrofon (default 10 detik), PCM 16 kHz mono. */
object MicSampler {
    @SuppressLint("MissingPermission")
    suspend fun record(seconds: Int, onLevel: (Float, Float) -> Unit): ByteArray {
        val rate = AacRecorder.SAMPLE_RATE
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf, 32000))
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            throw IllegalStateException("Mikrofon tidak bisa dibuka. Mungkin sedang dipakai aplikasi lain.")
        }
        val total = rate * 2 * seconds
        val out = ByteArrayOutputStream(total)
        val buf = ByteArray(AacRecorder.CHUNK_BYTES)
        val analyzer = LevelAnalyzer()
        try {
            rec.startRecording()
            while (out.size() < total) {
                currentCoroutineContext().ensureActive()
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) break
                out.write(buf, 0, n)
                analyzer.feed(measurePcm16(buf, n))
                onLevel(analyzer.meter, out.size().toFloat() / total)
            }
        } finally {
            runCatching { rec.stop() }
            rec.release()
        }
        return out.toByteArray()
    }

    /** Ringkasan offline: rata-rata level dan apakah ada bagian yang pecah. */
    fun describe(pcm: ByteArray): Level = measurePcm16(pcm)
}

/** Membuat gelombang suara (level per 100 ms) dari file audio impor yang tidak punya data level. */
object WaveformExtractor {
    suspend fun compute(path: String): ByteArray {
        val ex = MediaExtractor()
        ex.setDataSource(path)
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: return ByteArray(0)
        val format = ex.getTrackFormat(track)
        ex.selectTrack(track)
        val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        val out = ByteArrayOutputStream()
        val window = rate * channels / 10 // sampel per 100 ms
        var sum = 0.0
        var count = 0
        var inputDone = false
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o >= 0) {
                    val ob = codec.getOutputBuffer(o)!!
                    ob.position(info.offset)
                    ob.limit(info.offset + info.size)
                    val shorts = ob.order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    while (shorts.hasRemaining()) {
                        val s = shorts.get().toDouble()
                        sum += s * s
                        if (++count >= window) {
                            val rms = sqrt(sum / count)
                            val db = if (rms < 1) -90.0 else 20 * log10(rms / 32768.0)
                            out.write(LevelAnalyzer.toByte(Level(db, 0)).toInt())
                            sum = 0.0
                            count = 0
                        }
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
            ex.release()
        }
        return out.toByteArray()
    }
}
