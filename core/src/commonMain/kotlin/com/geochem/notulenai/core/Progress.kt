package com.geochem.notulenai.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.exp
import kotlin.math.max

/**
 * Merangkai jawaban streaming Gemini (Server-Sent Events, baris "data: {...}").
 * Bagian "thought" (pemikiran model) dilewati, sama seperti pada jawaban biasa.
 */
class StreamAccumulator {
    private val json = Json { ignoreUnknownKeys = true }
    private val sb = StringBuilder()
    private var finish = ""
    private var blockReason = ""

    val text: String get() = sb.toString()

    /** Proses satu baris SSE. Mengembalikan true bila teks bertambah. */
    fun feedLine(line: String): Boolean {
        val t = line.trim()
        if (!t.startsWith("data:")) return false
        val payload = t.removePrefix("data:").trim()
        if (payload.isEmpty() || payload == "[DONE]") return false
        val o = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return false
        (o["promptFeedback"] as? JsonObject)?.get("blockReason")?.jsonPrimitive?.content?.let { blockReason = it }
        val c = (o["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return false
        c["finishReason"]?.jsonPrimitive?.content?.let { finish = it }
        val parts = (c["content"] as? JsonObject)?.get("parts") as? JsonArray ?: return false
        var added = false
        for (p in parts) {
            val po = p as? JsonObject ?: continue
            if (po["thought"]?.jsonPrimitive?.booleanOrNull == true) continue
            val piece = po["text"]?.jsonPrimitive?.content.orEmpty()
            if (piece.isNotEmpty()) {
                sb.append(piece)
                added = true
            }
        }
        return added
    }

    /** Teks akhir, dengan pesan yang sama seperti jawaban biasa bila kosong atau terpotong. */
    fun finish(): String {
        val out = sb.toString().trim()
        if (out.isEmpty()) {
            if (blockReason.isNotEmpty()) throw GeminiException("Gemini tidak memberi jawaban ($blockReason).")
            throw GeminiException("Jawaban Gemini kosong" + (if (finish.isNotEmpty()) " ($finish)." else ".") + " Coba lagi.")
        }
        return if (finish == "MAX_TOKENS") {
            "$out\n\n[Catatan: hasil terpotong karena melebihi batas panjang jawaban model.]"
        } else out
    }
}

/**
 * Perkiraan progres proses AI dalam satu angka 0..1.
 *
 * Tahap dan porsinya: unggah 0–20%, Gemini membaca audio 20–25%, transkrip 25–85%,
 * notulen 85–100%. Hanya unggah yang terukur pasti; tahap lain diperkirakan dari
 * teks yang sudah masuk. Angka ditahan di bawah 100% sampai proses benar-benar selesai.
 */
object ProcessProgress {
    const val UPLOAD_END = 0.20f
    const val READY_END = 0.25f
    const val TRANSCRIPT_END = 0.85f

    /** Rata-rata huruf transkrip per menit rekaman (±130 kata, label waktu dan nama pembicara). */
    const val CHARS_PER_MINUTE = 900.0

    private val stamp = Regex("\\[(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\]")

    fun upload(pct: Int): Float = UPLOAD_END * (pct.coerceIn(0, 100) / 100f)

    /**
     * Seberapa jauh transkrip (0..1). Utamanya dari label waktu terakhir dibanding durasi
     * rekaman; bila belum ada label waktu, dari panjang teks dibanding perkiraan panjang.
     */
    fun transcriptFraction(partial: String, durationMs: Long): Float {
        if (partial.isBlank()) return 0f
        val lastMs = lastTimestampMs(partial)
        val ratio = when {
            durationMs > 0 && lastMs > 0 -> lastMs.toDouble() / durationMs
            durationMs > 0 -> partial.length / (durationMs / 60_000.0 * CHARS_PER_MINUTE)
            else -> partial.length / 20_000.0
        }
        return soften(ratio)
    }

    fun transcriptOverall(partial: String, durationMs: Long): Float =
        READY_END + (TRANSCRIPT_END - READY_END) * transcriptFraction(partial, durationMs)

    /** Seberapa jauh notulen (0..1), dari panjang teks dibanding perkiraan panjang notulen. */
    fun minutesFraction(partialLength: Int, transcriptLength: Int): Float {
        if (partialLength <= 0) return 0f
        val expected = (transcriptLength * 0.25).coerceIn(2_500.0, 12_000.0)
        return soften(partialLength / expected)
    }

    /** Progres total untuk tahap notulen. [start] = 0 bila hanya menyusun notulen. */
    fun minutesOverall(partialLength: Int, transcriptLength: Int, start: Float = TRANSCRIPT_END): Float =
        start + (1f - start) * minutesFraction(partialLength, transcriptLength) * 0.99f

    fun lastTimestampMs(text: String): Long {
        var best = 0L
        for (m in stamp.findAll(text)) {
            val a = m.groupValues[1].toLong()
            val b = m.groupValues[2].toLong()
            val c = m.groupValues[3]
            val ms = if (c.isEmpty()) (a * 60 + b) * 1000 else (a * 3600 + b * 60 + c.toLong()) * 1000
            best = max(best, ms)
        }
        return best
    }

    /** Linear sampai 90%, lalu melambat mendekati 99% (perkiraan bisa meleset). */
    fun soften(ratio: Double): Float {
        val r = ratio.coerceAtLeast(0.0)
        val v = if (r <= 0.9) r else 0.9 + 0.09 * (1 - exp(-(r - 0.9) * 10))
        return v.coerceAtMost(0.99).toFloat()
    }

    fun percent(progress: Float): Int = (progress * 100).toInt().coerceIn(0, 99)
}
