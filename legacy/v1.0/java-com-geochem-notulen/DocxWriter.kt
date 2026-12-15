package com.geochem.notulen

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Mengubah notulen (Markdown sederhana) menjadi file Word .docx.
 * Mendukung: judul (#, ##, ###), poin (-, *), daftar bernomor, tabel (| a | b |), dan **tebal**.
 * Huruf: Aptos 11 pt, kertas A4.
 */
object DocxWriter {

    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val PAGE_TEXT_WIDTH = 9026 // A4 (11906) - margin kiri/kanan 1440

    fun write(markdown: String, out: File) {
        val body = buildBody(markdown)
        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="$W"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body></w:document>"""

        ZipOutputStream(FileOutputStream(out)).use { zip ->
            fun put(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put("[Content_Types].xml", CONTENT_TYPES)
            put("_rels/.rels", ROOT_RELS)
            put("word/_rels/document.xml.rels", DOC_RELS)
            put("word/styles.xml", STYLES)
            put("word/document.xml", document)
        }
    }

    private fun buildBody(md: String): String {
        val sb = StringBuilder()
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
                if (rows.isNotEmpty()) sb.append(table(rows))
                continue
            }

            when {
                t.isEmpty() -> {}
                t.matches(Regex("^-{3,}$|^\\*{3,}$|^_{3,}$")) -> {}
                t.startsWith("### ") || t.startsWith("#### ") ->
                    sb.append(paragraph(t.trimStart('#').trim(), style = "Heading3"))
                t.startsWith("## ") -> sb.append(paragraph(t.substring(3).trim(), style = "Heading2"))
                t.startsWith("# ") -> sb.append(paragraph(t.substring(2).trim(), style = "Heading1"))
                t.startsWith("- ") || t.startsWith("* ") || t.startsWith("• ") -> {
                    val level = indent / 2
                    sb.append(listItem("•", t.substring(2).trim(), level))
                }
                Regex("^(\\d+)[.)]\\s+(.*)$").matches(t) -> {
                    val mr = Regex("^(\\d+)[.)]\\s+(.*)$").find(t)!!
                    val level = indent / 2
                    sb.append(listItem(mr.groupValues[1] + ".", mr.groupValues[2], level))
                }
                else -> sb.append(paragraph(t))
            }
            i++
        }
        return sb.toString()
    }

    private fun isSeparatorRow(row: String): Boolean =
        row.replace(Regex("[|:\\-\\s]"), "").isEmpty() && row.contains("-")

    private fun splitRow(row: String): List<String> {
        var r = row.trim()
        if (r.startsWith("|")) r = r.substring(1)
        if (r.endsWith("|")) r = r.substring(0, r.length - 1)
        return r.split("|").map { it.trim() }
    }

    private fun paragraph(text: String, style: String? = null, extraPPr: String = ""): String {
        val pStyle = if (style != null) "<w:pStyle w:val=\"$style\"/>" else ""
        val pPr = if (pStyle.isNotEmpty() || extraPPr.isNotEmpty()) "<w:pPr>$pStyle$extraPPr</w:pPr>" else ""
        return "<w:p>$pPr${runs(text)}</w:p>"
    }

    private fun listItem(marker: String, text: String, level: Int): String {
        val left = 360 + 360 * level.coerceIn(0, 4)
        val pPr = "<w:spacing w:after=\"60\"/><w:ind w:left=\"$left\" w:hanging=\"360\"/>"
        return "<w:p><w:pPr>$pPr</w:pPr>${run(marker, false)}<w:r><w:tab/></w:r>${runs(text)}</w:p>"
    }

    private fun table(rows: List<List<String>>): String {
        val cols = rows.maxOf { it.size }.coerceAtLeast(1)
        val widths = columnWidths(rows, cols)
        val sb = StringBuilder()
        sb.append("<w:tbl><w:tblPr><w:tblW w:w=\"$PAGE_TEXT_WIDTH\" w:type=\"dxa\"/><w:tblBorders>")
        for (side in listOf("top", "left", "bottom", "right", "insideH", "insideV")) {
            sb.append("<w:$side w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"8EA9C8\"/>")
        }
        sb.append("</w:tblBorders><w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid>")
        for (w in widths) sb.append("<w:gridCol w:w=\"$w\"/>")
        sb.append("</w:tblGrid>")
        rows.forEachIndexed { r, row ->
            val header = r == 0
            sb.append("<w:tr>")
            if (header) sb.append("<w:trPr><w:tblHeader/></w:trPr>")
            for (c in 0 until cols) {
                val text = row.getOrElse(c) { "" }
                val shd = if (header) "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"D6E4F5\"/>" else ""
                sb.append("<w:tc><w:tcPr><w:tcW w:w=\"${widths[c]}\" w:type=\"dxa\"/>$shd</w:tcPr>")
                sb.append("<w:p><w:pPr><w:spacing w:before=\"40\" w:after=\"40\"/></w:pPr>")
                sb.append(runs(text, forceBold = header))
                sb.append("</w:p></w:tc>")
            }
            sb.append("</w:tr>")
        }
        sb.append("</w:tbl><w:p><w:pPr><w:spacing w:after=\"0\"/></w:pPr></w:p>")
        return sb.toString()
    }

    /** Lebar kolom sebanding panjang isi, dengan batas minimum. */
    private fun columnWidths(rows: List<List<String>>, cols: Int): List<Int> {
        val weights = DoubleArray(cols) { c ->
            val longest = rows.maxOf { it.getOrElse(c) { "" }.length }
            longest.coerceIn(3, 60).toDouble()
        }
        val sum = weights.sum()
        val minW = 700
        val raw = weights.map { (it / sum * PAGE_TEXT_WIDTH).toInt().coerceAtLeast(minW) }
        val scale = PAGE_TEXT_WIDTH.toDouble() / raw.sum()
        return raw.map { (it * scale).toInt() }
    }

    /** Teks dengan **tebal** -> beberapa run. Tanda ` dan * tunggal dibuang. */
    private fun runs(text: String, forceBold: Boolean = false): String {
        val clean = text.replace("`", "").replace("<br>", " ").replace("<br/>", " ")
        val sb = StringBuilder()
        val parts = clean.split("**")
        parts.forEachIndexed { idx, part ->
            if (part.isEmpty()) return@forEachIndexed
            val bold = forceBold || idx % 2 == 1
            val p = part.replace(Regex("(?<![\\w*])\\*(?!\\s)([^*]+?)\\*(?![\\w*])"), "$1")
            sb.append(run(p, bold))
        }
        return sb.toString()
    }

    private fun run(text: String, bold: Boolean): String {
        val rPr = if (bold) "<w:rPr><w:b/><w:bCs/></w:rPr>" else ""
        return "<w:r>$rPr<w:t xml:space=\"preserve\">${esc(text)}</w:t></w:r>"
    }

    private fun esc(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                // Buang karakter kontrol yang tidak sah di XML
                ch.code < 0x20 && ch != '\t' -> {}
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private const val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/></Types>"""

    private const val ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>"""

    private const val DOC_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>"""

    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Aptos" w:hAnsi="Aptos" w:eastAsia="Aptos" w:cs="Aptos"/><w:sz w:val="22"/><w:szCs w:val="22"/><w:lang w:val="id-ID"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="120" w:line="276" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style><w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/><w:pPr><w:keepNext/><w:spacing w:before="120" w:after="200"/><w:jc w:val="center"/><w:outlineLvl w:val="0"/></w:pPr><w:rPr><w:b/><w:bCs/><w:color w:val="1F4E79"/><w:sz w:val="32"/><w:szCs w:val="32"/></w:rPr></w:style><w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/><w:pPr><w:keepNext/><w:spacing w:before="240" w:after="80"/><w:outlineLvl w:val="1"/></w:pPr><w:rPr><w:b/><w:bCs/><w:color w:val="1F4E79"/><w:sz w:val="26"/><w:szCs w:val="26"/></w:rPr></w:style><w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:basedOn w:val="Normal"/><w:next w:val="Normal"/><w:qFormat/><w:pPr><w:keepNext/><w:spacing w:before="160" w:after="60"/><w:outlineLvl w:val="2"/></w:pPr><w:rPr><w:b/><w:bCs/><w:sz w:val="23"/><w:szCs w:val="23"/></w:rPr></w:style><w:style w:type="table" w:default="1" w:styleId="TableNormal"><w:name w:val="Normal Table"/><w:uiPriority w:val="99"/><w:semiHidden/><w:tblPr><w:tblInd w:w="0" w:type="dxa"/><w:tblCellMar><w:top w:w="0" w:type="dxa"/><w:left w:w="108" w:type="dxa"/><w:bottom w:w="0" w:type="dxa"/><w:right w:w="108" w:type="dxa"/></w:tblCellMar></w:tblPr></w:style></w:styles>"""
}
