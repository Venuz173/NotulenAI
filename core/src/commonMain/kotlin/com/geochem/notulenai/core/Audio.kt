package com.geochem.notulenai.core

import okio.Buffer
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Bungkus PCM 16-bit menjadi file WAV (untuk potongan teks langsung dan uji mikrofon). */
fun pcm16ToWav(pcm: ByteArray, sampleRate: Int, channels: Int = 1): ByteArray {
    val b = Buffer()
    val byteRate = sampleRate * channels * 2
    b.writeUtf8("RIFF")
    b.writeIntLe(36 + pcm.size)
    b.writeUtf8("WAVE")
    b.writeUtf8("fmt ")
    b.writeIntLe(16)
    b.writeShortLe(1)
    b.writeShortLe(channels)
    b.writeIntLe(sampleRate)
    b.writeIntLe(byteRate)
    b.writeShortLe(channels * 2)
    b.writeShortLe(16)
    b.writeUtf8("data")
    b.writeIntLe(pcm.size)
    b.write(pcm)
    return b.readByteArray()
}

/** Level satu potongan PCM 16-bit little-endian. */
data class Level(val rmsDb: Double, val peak: Int)

fun measurePcm16(pcm: ByteArray, length: Int = pcm.size): Level {
    var sum = 0.0
    var peak = 0
    var n = 0
    var i = 0
    while (i + 1 < length) {
        val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toInt()
        val a = if (s < 0) -s else s
        if (a > peak) peak = a
        sum += s.toDouble() * s
        n++
        i += 2
    }
    if (n == 0) return Level(-90.0, 0)
    val rms = sqrt(sum / n)
    val db = if (rms < 1.0) -90.0 else 20 * log10(rms / 32768.0)
    return Level(db, peak)
}

enum class SoundWarning(val message: String) {
    NONE(""),
    TOO_QUIET("Suara terlalu pelan. Dekatkan HP ke pembicara."),
    CLIPPING("Suara terlalu keras atau pecah. Jauhkan HP sedikit."),
    NOISY("Bising latar terus-menerus. Cari tempat lebih tenang atau dekatkan HP ke pembicara."),
}

/**
 * Menilai kualitas suara dari level tiap ±100 ms, tanpa internet.
 * Peringatan baru muncul setelah beberapa detik supaya tidak berkedip.
 */
class LevelAnalyzer {
    private val db = ArrayDeque<Double>()
    private val peaks = ArrayDeque<Int>()
    private val window = 100 // 10 detik

    /** 0..1 untuk meter suara. */
    var meter = 0f
        private set
    var warning = SoundWarning.NONE
        private set

    fun feed(level: Level): SoundWarning {
        db.addLast(level.rmsDb)
        peaks.addLast(level.peak)
        if (db.size > window) db.removeFirst()
        if (peaks.size > window) peaks.removeFirst()
        meter = ((level.rmsDb + 60.0) / 60.0).coerceIn(0.0, 1.0).toFloat()

        if (db.size < 40) return SoundWarning.NONE.also { warning = it }
        val last3s = peaks.takeLast(30)
        val last8s = db.takeLast(80)
        warning = when {
            last3s.count { it >= 32000 } >= 3 -> SoundWarning.CLIPPING
            last8s.size >= 60 && last8s.max() < -45.0 -> SoundWarning.TOO_QUIET
            db.size >= window && db.min() > -32.0 -> SoundWarning.NOISY
            else -> SoundWarning.NONE
        }
        return warning
    }

    companion object {
        /** Level 0..255 untuk disimpan sebagai gelombang. */
        fun toByte(level: Level): Byte = (max(0.0, (level.rmsDb + 60.0) / 60.0).coerceAtMost(1.0) * 255).toInt().toByte()
    }
}
