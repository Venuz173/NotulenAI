package com.geochem.notulenai.core

/** Potongan Markdown sederhana yang dipakai notulen (judul, poin, tabel, paragraf). */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    /** marker = "•" untuk poin biasa, atau "1." untuk daftar bernomor. */
    data class ListItem(val marker: String, val text: String, val level: Int) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
}

/** Satu potongan teks dengan gaya tebal atau tidak. */
data class Span(val text: String, val bold: Boolean)

private val numbered = Regex("^(\\d+)[.)]\\s+(.*)$")

fun parseMarkdown(md: String): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    val lines = md.replace("\r\n", "\n").split("\n")
    var i = 0
    while (i < lines.size) {
        val raw = lines[i].trimEnd()
        val t = raw.trimStart()
        val indent = raw.length - t.length
        if (t.startsWith("|")) {
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                val row = lines[i].trim()
                if (!isSeparatorRow(row)) rows.add(splitRow(row))
                i++
            }
            if (rows.isNotEmpty()) out.add(MdBlock.Table(rows))
            continue
        }
        when {
            t.isEmpty() -> {}
            t.matches(Regex("^-{3,}$|^\\*{3,}$|^_{3,}$")) -> {}
            t.startsWith("#") -> {
                val level = t.takeWhile { it == '#' }.length.coerceIn(1, 4)
                out.add(MdBlock.Heading(level, t.trimStart('#').trim()))
            }
            t.startsWith("- ") || t.startsWith("* ") || t.startsWith("• ") ->
                out.add(MdBlock.ListItem("•", t.substring(2).trim(), indent / 2))
            numbered.matches(t) -> {
                val m = numbered.find(t)!!
                out.add(MdBlock.ListItem(m.groupValues[1] + ".", m.groupValues[2], indent / 2))
            }
            else -> {
                val last = out.lastOrNull()
                // Gabungkan baris paragraf yang berurutan
                if (last is MdBlock.Paragraph && i > 0 && lines[i - 1].isNotBlank()) {
                    out[out.size - 1] = MdBlock.Paragraph(last.text + " " + t)
                } else {
                    out.add(MdBlock.Paragraph(t))
                }
            }
        }
        i++
    }
    return out
}

fun isSeparatorRow(row: String): Boolean =
    row.replace(Regex("[|:\\-\\s]"), "").isEmpty() && row.contains("-")

fun splitRow(row: String): List<String> {
    var r = row.trim()
    if (r.startsWith("|")) r = r.substring(1)
    if (r.endsWith("|")) r = r.substring(0, r.length - 1)
    return r.split("|").map { it.trim() }
}

/** Teks dengan **tebal** -> potongan. Tanda ` dan *miring* tunggal dibuang. */
fun inlineSpans(text: String, forceBold: Boolean = false): List<Span> {
    val clean = text.replace("`", "").replace("<br>", " ").replace("<br/>", " ")
    val out = mutableListOf<Span>()
    clean.split("**").forEachIndexed { idx, part ->
        if (part.isEmpty()) return@forEachIndexed
        val p = part.replace(Regex("(?<![\\w*])\\*(?!\\s)([^*]+?)\\*(?![\\w*])"), "$1")
        out.add(Span(p, forceBold || idx % 2 == 1))
    }
    return out
}

fun plainInline(text: String): String = inlineSpans(text).joinToString("") { it.text }

// ---------------- Ringkasan dari notulen ----------------

data class ActionItem(val task: String, val pic: String, val due: String)

/**
 * Isi notulen yang sudah dipilah, untuk tab Ringkasan dan Notulen.
 * Dibuat dari notulen yang sama, tanpa panggilan AI tambahan.
 */
data class MinutesSummary(
    val title: String,
    val header: List<Pair<String, String>>,
    val agenda: List<String>,
    val summary: String,
    val decisions: List<String>,
    val actions: List<ActionItem>,
    val openIssues: List<String>,
    val closing: String,
) {
    val isEmpty get() = summary.isBlank() && decisions.isEmpty() && actions.isEmpty() && openIssues.isEmpty()
}

private val sectionHeading = Regex("^##\\s*(\\d+)[.)]?\\s*(.*)$")

private fun isPlaceholder(s: String) = s.isBlank() || s.trim() in setOf("-", "–", "—", "...", "…", "(tidak ada)", "Tidak ada", "None", "N/A")

/** Pilah notulen berdasarkan nomor bagian (## 1. Agenda ... ## 7. Penutup), sehingga notulen berbahasa Inggris juga terbaca. */
fun parseMinutes(md: String): MinutesSummary {
    val blocks = parseMarkdown(md)
    var title = ""
    val header = mutableListOf<Pair<String, String>>()
    val sections = mutableMapOf<Int, MutableList<MdBlock>>()
    var current = 0
    for (b in blocks) {
        if (b is MdBlock.Heading && b.level == 1 && title.isEmpty()) {
            title = plainInline(b.text)
            continue
        }
        if (b is MdBlock.Heading && b.level == 2) {
            val m = sectionHeading.find("## " + b.text)
            current = m?.groupValues?.get(1)?.toIntOrNull() ?: (current + 1)
            sections.getOrPut(current) { mutableListOf() }
            continue
        }
        if (current == 0 && b is MdBlock.Table && header.isEmpty()) {
            for ((idx, row) in b.rows.withIndex()) {
                if (row.size < 2) continue
                // Lewati baris judul tabel seperti "Keterangan | Isi"
                if (idx == 0 && row[0].replace("*", "").trim().lowercase() in setOf("keterangan", "item", "uraian", "field")) continue
                val key = plainInline(row[0])
                val value = plainInline(row.drop(1).joinToString(" "))
                if (key.isNotBlank()) header.add(key to value)
            }
            continue
        }
        sections.getOrPut(current) { mutableListOf() }.add(b)
    }

    fun listOf(n: Int): List<String> = sections[n].orEmpty().mapNotNull {
        when (it) {
            is MdBlock.ListItem -> plainInline(it.text)
            is MdBlock.Paragraph -> plainInline(it.text)
            else -> null
        }
    }.filterNot(::isPlaceholder)

    fun textOf(n: Int): String = sections[n].orEmpty().mapNotNull {
        when (it) {
            is MdBlock.Paragraph -> plainInline(it.text)
            is MdBlock.ListItem -> plainInline(it.text)
            else -> null
        }
    }.filterNot(::isPlaceholder).joinToString("\n")

    val actions = mutableListOf<ActionItem>()
    for (b in sections[5].orEmpty()) {
        when (b) {
            is MdBlock.Table -> {
                for ((idx, row) in b.rows.withIndex()) {
                    if (idx == 0 && row.any { c -> c.contains("PIC", true) || c.contains("Tindakan", true) || c.contains("Action", true) }) continue
                    // Kolom: No | Tindakan | PIC | Tenggat (kolom No boleh tidak ada)
                    val cells = if (row.size >= 4) row.drop(1) else row
                    val task = plainInline(cells.getOrElse(0) { "" })
                    if (isPlaceholder(task)) continue
                    val pic = plainInline(cells.getOrElse(1) { "" }).let { if (isPlaceholder(it)) "" else it }
                    val due = plainInline(cells.getOrElse(2) { "" }).let { if (isPlaceholder(it)) "" else it }
                    actions.add(ActionItem(task, pic, due))
                }
            }
            is MdBlock.ListItem -> {
                val t = plainInline(b.text)
                if (!isPlaceholder(t)) actions.add(ActionItem(t, "", ""))
            }
            else -> {}
        }
    }

    return MinutesSummary(
        title = title,
        header = header,
        agenda = listOf(1),
        summary = textOf(2),
        decisions = listOf(4),
        actions = actions,
        openIssues = listOf(6),
        closing = textOf(7),
    )
}

/** Notulen tanpa judul dan tabel identitas di atas (dipakai tab Notulen yang menampilkan identitas sebagai daftar label–isi). */
fun minutesBody(md: String): List<MdBlock> {
    val blocks = parseMarkdown(md)
    val firstSection = blocks.indexOfFirst { it is MdBlock.Heading && it.level == 2 }
    return if (firstSection < 0) blocks.filterNot { it is MdBlock.Heading && it.level == 1 } else blocks.drop(firstSection)
}

// ---------------- Transkrip ----------------

data class TranscriptLine(val atMs: Long?, val speaker: String?, val text: String)

private val transcriptLine = Regex("^\\[(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\]\\s*(?:([^:\\[\\]]{1,40}):\\s*)?(.*)$")

fun parseTranscript(t: String): List<TranscriptLine> =
    t.replace("\r\n", "\n").split("\n").map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
        val m = transcriptLine.find(line)
        if (m == null) {
            TranscriptLine(null, null, line)
        } else {
            val a = m.groupValues[1].toLong()
            val b = m.groupValues[2].toLong()
            val c = m.groupValues[3]
            val ms = if (c.isEmpty()) (a * 60 + b) * 1000 else (a * 3600 + b * 60 + c.toLong()) * 1000
            TranscriptLine(ms, m.groupValues[4].trim().ifEmpty { null }, m.groupValues[5])
        }
    }

/** Cari label waktu [mm:ss] atau [jj:mm:ss] dalam teks (mis. jawaban Tanya AI). */
fun findTimestamps(text: String): List<Pair<String, Long>> =
    Regex("\\[(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\]").findAll(text).map { m ->
        val a = m.groupValues[1].toLong()
        val b = m.groupValues[2].toLong()
        val c = m.groupValues[3]
        val ms = if (c.isEmpty()) (a * 60 + b) * 1000 else (a * 3600 + b * 60 + c.toLong()) * 1000
        m.value to ms
    }.distinctBy { it.second }.toList()
