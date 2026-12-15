package com.geochem.notulenai.core

import kotlinx.datetime.Clock
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private fun Int.pad2() = toString().padStart(2, '0')

/** 3723000 -> "01:02:03" */
fun formatDuration(ms: Long): String {
    val s = (if (ms < 0) 0 else ms) / 1000
    return "${(s / 3600).toInt().pad2()}:${((s % 3600) / 60).toInt().pad2()}:${(s % 60).toInt().pad2()}"
}

/** Label waktu singkat: "05:07" atau "1:02:03" bila lebih dari satu jam. */
fun formatClock(ms: Long): String {
    val s = (if (ms < 0) 0 else ms) / 1000
    val h = s / 3600
    val m = ((s % 3600) / 60).toInt()
    val sec = (s % 60).toInt()
    return if (h > 0) "$h:${m.pad2()}:${sec.pad2()}" else "${m.pad2()}:${sec.pad2()}"
}

/** "1 jam 5 mnt", "12 mnt", "45 dtk" */
fun formatDurationShort(ms: Long): String {
    val s = (if (ms < 0) 0 else ms) / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    return when {
        h > 0 && m > 0 -> "$h jam $m mnt"
        h > 0 -> "$h jam"
        m > 0 -> "$m mnt"
        else -> "$s dtk"
    }
}

/** ID, tanggal dan jam untuk rapat yang dibuat sekarang. */
data class NowStamp(val id: String, val date: String, val time: String, val year: Int)

fun nowStamp(): NowStamp {
    val t = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    val date = "${t.year}-${t.monthNumber.pad2()}-${t.dayOfMonth.pad2()}"
    val id = "${t.year}${t.monthNumber.pad2()}${t.dayOfMonth.pad2()}_${t.hour.pad2()}${t.minute.pad2()}${t.second.pad2()}"
    return NowStamp(id, date, "${t.hour.pad2()}:${t.minute.pad2()}", t.year)
}

private val HARI = mapOf(
    DayOfWeek.MONDAY to "Senin", DayOfWeek.TUESDAY to "Selasa", DayOfWeek.WEDNESDAY to "Rabu",
    DayOfWeek.THURSDAY to "Kamis", DayOfWeek.FRIDAY to "Jumat", DayOfWeek.SATURDAY to "Sabtu",
    DayOfWeek.SUNDAY to "Minggu",
)
private val BULAN = listOf(
    "Januari", "Februari", "Maret", "April", "Mei", "Juni",
    "Juli", "Agustus", "September", "Oktober", "November", "Desember",
)
private val BULAN_PENDEK = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
private val MONTHS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)

/** "2026-12-14" -> "Senin, 14 Desember 2026" (atau bahasa Inggris). */
fun longDate(isoDate: String, english: Boolean = false): String {
    val d = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return isoDate
    return if (english) {
        val day = d.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
        "$day, ${MONTHS[d.monthNumber - 1]} ${d.dayOfMonth}, ${d.year}"
    } else {
        "${HARI[d.dayOfWeek]}, ${d.dayOfMonth} ${BULAN[d.monthNumber - 1]} ${d.year}"
    }
}

/** "2026-12-14" -> "14 Des 2026" */
fun shortDate(isoDate: String): String {
    val d = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return isoDate
    return "${d.dayOfMonth} ${BULAN_PENDEK[d.monthNumber - 1]} ${d.year}"
}

/** Jam selesai = jam mulai + durasi (perkiraan). */
fun endTime(startTime: String, durationMs: Long): String {
    val parts = startTime.split(":")
    val h = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return ""
    val m = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: return ""
    val end = (h * 60 + m + (durationMs / 60000).toInt()) % (24 * 60)
    return "${(end / 60).pad2()}:${(end % 60).pad2()}"
}

/** Nama file aman: hanya huruf, angka, spasi, titik, garis bawah, tanda hubung. */
fun safeFileName(s: String): String {
    val cleaned = s.map { if (it.isLetterOrDigit() || it in " ._-") it else ' ' }.joinToString("")
        .replace(Regex("\\s+"), " ").trim()
    return cleaned.take(80).trim().ifEmpty { "Notulen" }
}

/** Inisial untuk avatar peserta: "Budi Santoso" -> "BS", "Pak Hendra" -> "PH". */
fun initials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}

/** Menyesuaikan tipe file audio dengan yang diterima Gemini. */
fun normalizeAudioMime(mime: String, fileName: String): String {
    val m = mime.lowercase()
    val ext = fileName.substringAfterLast('.', "").lowercase()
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
    val m = mime.lowercase()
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

/** Buang pembungkus ```markdown ... ``` bila model menambahkannya. */
fun stripCodeFence(s: String): String {
    var t = s.trim()
    if (t.startsWith("```")) {
        t = t.substringAfter('\n', "")
        if (t.trimEnd().endsWith("```")) t = t.trimEnd().removeSuffix("```")
    }
    return t.trim()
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

/** Teks polos tanpa tanda Markdown, untuk file .txt. */
fun markdownToPlain(md: String): String {
    val out = StringBuilder()
    for (raw in md.lines()) {
        val t = raw.trimEnd()
        val s = t.trimStart()
        when {
            s.startsWith("|") && s.replace(Regex("[|:\\-\\s]"), "").isEmpty() -> continue
            s.startsWith("#") -> {
                val h = s.trimStart('#').trim().replace("**", "")
                if (out.isNotEmpty()) out.append('\n')
                out.append(h.uppercase()).append('\n')
            }
            s.startsWith("|") -> {
                val cells = s.trim('|').split("|").map { it.trim().replace("**", "") }
                out.append(cells.joinToString("  |  ")).append('\n')
            }
            else -> out.append(t.replace("**", "")).append('\n')
        }
    }
    return out.toString().trim() + "\n"
}

/** Bandingkan versi: "v1.10.0" > "1.9" */
fun isNewerVersion(remote: String, current: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
        .substringBefore('-').split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    val a = parts(remote)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}
