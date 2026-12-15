package com.geochem.notulen

import android.content.Context
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Locale

const val DEFAULT_MODEL = "gemini-flash-latest"

const val DEFAULT_GLOSSARY =
    "PT Geochem Survei Internasional, geolistrik, resistivitas, Schlumberger, Wenner, " +
        "dipole-dipole, VES, batimetri, echosounder, sub-bottom profiler, pasang surut, " +
        "topografi, GPS RTK, total station, CPTu, sondir, bor, laporan akhir, BAST, SPK, RAB, termin"

object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun apiKey(ctx: Context): String = (sp(ctx).getString("api_key", "") ?: "").trim()
    fun model(ctx: Context): String =
        (sp(ctx).getString("model", DEFAULT_MODEL) ?: "").trim().removePrefix("models/").ifEmpty { DEFAULT_MODEL }
    fun company(ctx: Context): String =
        sp(ctx).getString("company", "PT Geochem Survei Internasional") ?: ""
    fun notulis(ctx: Context): String = sp(ctx).getString("notulis", "") ?: ""
    fun english(ctx: Context): Boolean = sp(ctx).getBoolean("english", false)
    fun glossary(ctx: Context): String = sp(ctx).getString("glossary", DEFAULT_GLOSSARY) ?: ""

    fun save(
        ctx: Context, apiKey: String, model: String, company: String,
        notulis: String, english: Boolean, glossary: String
    ) {
        sp(ctx).edit()
            .putString("api_key", apiKey.trim())
            .putString("model", model.trim().removePrefix("models/"))
            .putString("company", company.trim())
            .putString("notulis", notulis.trim())
            .putBoolean("english", english)
            .putString("glossary", glossary.trim())
            .apply()
    }
}

fun formatDuration(ms: Long): String {
    val s = (if (ms < 0) 0 else ms) / 1000
    return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
}

/** "2026-12-14" -> "Senin, 14 Desember 2026" */
fun longDate(isoDate: String, english: Boolean = false): String {
    return try {
        val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate) ?: return isoDate
        val loc = if (english) Locale.US else Locale.forLanguageTag("id-ID")
        val pattern = if (english) "EEEE, d MMMM yyyy" else "EEEE, d MMMM yyyy"
        SimpleDateFormat(pattern, loc).format(d)
    } catch (e: Exception) {
        isoDate
    }
}

/** Jam selesai = jam mulai + durasi (perkiraan). */
fun endTime(startTime: String, durationMs: Long): String {
    return try {
        val parts = startTime.split(":")
        val startMin = parts[0].trim().toInt() * 60 + parts[1].trim().toInt()
        val end = (startMin + (durationMs / 60000).toInt()) % (24 * 60)
        String.format(Locale.US, "%02d:%02d", end / 60, end % 60)
    } catch (e: Exception) {
        ""
    }
}

/** Nama file aman: hanya huruf, angka, spasi, titik, garis bawah, tanda hubung. */
fun safeFileName(s: String): String {
    val cleaned = s.replace(Regex("[^\\p{L}\\p{N} ._-]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    return cleaned.take(80).trim().ifEmpty { "Notulen" }
}

/** Menyesuaikan tipe file audio dengan yang diterima Gemini. */
fun normalizeAudioMime(mime: String, fileName: String): String {
    val m = mime.lowercase(Locale.US)
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    return when {
        m.contains("aac") || ext == "aac" -> "audio/aac"
        m.contains("mpeg") || m.contains("mp3") || ext == "mp3" -> "audio/mp3"
        m.contains("wav") || ext == "wav" -> "audio/wav"
        m.contains("opus") || ext == "opus" -> "audio/opus"
        m.contains("ogg") || ext == "ogg" -> "audio/ogg"
        m.contains("flac") || ext == "flac" -> "audio/flac"
        m.contains("aiff") || ext == "aiff" || ext == "aif" -> "audio/aiff"
        m.contains("webm") || ext == "webm" -> "audio/webm"
        m.contains("m4a") || m.contains("mp4") || ext == "m4a" || ext == "mp4" -> "audio/m4a"
        m.contains("amr") || ext == "amr" -> "audio/amr"
        m.startsWith("audio/") -> m
        else -> "audio/mpeg"
    }
}

fun extensionForMime(mime: String): String {
    val m = mime.lowercase(Locale.US)
    return when {
        m.contains("aac") -> "aac"
        m.contains("mpeg") || m.contains("mp3") -> "mp3"
        m.contains("wav") -> "wav"
        m.contains("ogg") || m.contains("opus") -> "ogg"
        m.contains("flac") -> "flac"
        m.contains("webm") -> "webm"
        m.contains("amr") -> "amr"
        m.contains("m4a") || m.contains("mp4") -> "m4a"
        else -> "audio"
    }
}

/** Pesan galat yang mudah dipahami. */
fun friendlyError(e: Throwable): String = when (e) {
    is UnknownHostException -> "Tidak ada koneksi internet. Periksa Wi-Fi/data seluler lalu coba lagi."
    is SocketTimeoutException -> "Waktu habis menunggu jawaban Gemini. Coba lagi dengan sinyal yang lebih stabil."
    is GeminiException -> e.message ?: "Terjadi kesalahan pada Gemini."
    else -> "Terjadi kesalahan: ${e.message ?: e.javaClass.simpleName}"
}

/** Ubah Markdown ke teks yang enak dibaca di WhatsApp/email. */
fun markdownToChat(md: String): String {
    val out = StringBuilder()
    for (raw in md.lines()) {
        val line = raw.trimEnd()
        val t = line.trimStart()
        when {
            t.startsWith("|") && t.replace(Regex("[|:\\-\\s]"), "").isEmpty() -> continue
            t.startsWith("#") -> {
                val h = t.trimStart('#').trim().replace("**", "")
                out.append("*").append(h).append("*\n")
            }
            t.startsWith("|") -> {
                val cells = t.trim('|').split("|").map { it.trim().replace("**", "") }
                out.append(cells.filter { it.isNotEmpty() }.joinToString(" | ")).append('\n')
            }
            else -> out.append(line.replace("**", "*")).append('\n')
        }
    }
    return out.toString().trim()
}
