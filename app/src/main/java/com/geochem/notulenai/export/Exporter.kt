package com.geochem.notulenai.export

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.R
import com.geochem.notulenai.core.DocKind
import com.geochem.notulenai.core.DocxWriter
import com.geochem.notulenai.core.MdBlock
import com.geochem.notulenai.core.Meeting
import com.geochem.notulenai.core.inlineSpans
import com.geochem.notulenai.core.markdownToChat
import com.geochem.notulenai.core.markdownToPlain
import com.geochem.notulenai.core.parseMarkdown
import com.geochem.notulenai.core.safeFileName
import java.io.File

/** Ekspor dan berbagi: Word, PDF, TXT, teks, salin, file rekaman, Google Drive. */
object Exporter {
    const val WORD_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private const val DRIVE_PACKAGE = "com.google.android.apps.docs"

    private val repo get() = NotulenApp.instance.repo

    private fun exportDir(ctx: Context) = File(ctx.cacheDir, "export").apply { mkdirs() }

    private fun baseName(m: Meeting) = safeFileName("${m.title} ${m.date}")

    fun minutes(m: Meeting) = repo.readDoc(m.id, DocKind.MINUTES)
    fun transcript(m: Meeting) = repo.readDoc(m.id, DocKind.TRANSCRIPT)

    fun docx(ctx: Context, m: Meeting): File? {
        val md = minutes(m)
        if (md.isBlank()) return null
        return File(exportDir(ctx), "Notulen ${baseName(m)}.docx").apply { writeBytes(DocxWriter.write(md)) }
    }

    fun txt(ctx: Context, m: Meeting): File? {
        val md = minutes(m)
        val tr = transcript(m)
        if (md.isBlank() && tr.isBlank()) return null
        val text = buildString {
            if (md.isNotBlank()) append(markdownToPlain(md))
            if (tr.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("TRANSKRIP\n\n").append(tr.trim()).append('\n')
            }
        }
        return File(exportDir(ctx), "Notulen ${baseName(m)}.txt").apply { writeText(text) }
    }

    fun transcriptTxt(ctx: Context, m: Meeting): File? {
        val tr = transcript(m)
        if (tr.isBlank()) return null
        return File(exportDir(ctx), "Transkrip ${baseName(m)}.txt").apply { writeText(tr) }
    }

    fun audioCopy(ctx: Context, m: Meeting): File? {
        val src = File(repo.audioPath(m).toString())
        if (!src.exists()) return null
        return File(exportDir(ctx), "Rekaman ${baseName(m)}.${src.extension}").also { src.copyTo(it, overwrite = true) }
    }

    fun shareText(ctx: Context, m: Meeting) {
        val md = minutes(m)
        if (md.isBlank()) return toast(ctx, "Notulen belum dibuat.")
        val i = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Notulen: ${m.title}")
            .putExtra(Intent.EXTRA_TEXT, markdownToChat(md))
        ctx.startActivity(Intent.createChooser(i, "Kirim notulen lewat…"))
    }

    fun copy(ctx: Context, label: String, text: String) {
        if (text.isBlank()) return toast(ctx, "$label belum ada.")
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        toast(ctx, "$label disalin")
    }

    /** Word + transkrip + rekaman ke aplikasi Google Drive (tanpa login di Notulen AI). */
    fun saveToDrive(ctx: Context, m: Meeting) {
        val files = listOfNotNull(docx(ctx, m), transcriptTxt(ctx, m), audioCopy(ctx, m))
        if (files.isEmpty()) return toast(ctx, "Belum ada yang bisa disimpan.")
        share(ctx, files, "*/*", "Notulen: ${m.title}", DRIVE_PACKAGE)
    }

    fun share(ctx: Context, files: List<File>, mime: String, subject: String, targetPackage: String? = null) {
        val authority = "${ctx.packageName}.files"
        val uris = ArrayList<Uri>(files.map { FileProvider.getUriForFile(ctx, authority, it) })
        val i = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        i.type = mime
        i.putExtra(Intent.EXTRA_SUBJECT, subject)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (targetPackage != null) {
            i.setPackage(targetPackage)
            try {
                ctx.startActivity(i)
                return
            } catch (e: ActivityNotFoundException) {
                toast(ctx, "Aplikasi Google Drive tidak ditemukan. Pilih tujuan lain.")
                i.setPackage(null)
            }
        }
        ctx.startActivity(Intent.createChooser(i, "Simpan / bagikan ke…"))
    }

    fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    // ---------------- PDF ----------------

    fun pdf(ctx: Context, m: Meeting): File? {
        val md = minutes(m)
        if (md.isBlank()) return null
        val out = File(exportDir(ctx), "Notulen ${baseName(m)}.pdf")
        PdfRenderer(ctx).render(parseMarkdown(md), out)
        return out
    }

    /** Menggambar notulen ke PDF A4 dengan huruf Inter. */
    private class PdfRenderer(ctx: Context) {
        private val pageW = 595
        private val pageH = 842
        private val margin = 48f
        private val width = (pageW - 2 * margin).toInt()
        private val doc = PdfDocument()
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = 0f
        private var pageNo = 0
        private val inter: Typeface = ResourcesCompat.getFont(ctx, R.font.inter) ?: Typeface.DEFAULT
        private val navy = Color.rgb(0x0B, 0x2E, 0x59)
        private val line = Paint().apply { color = Color.rgb(0x8F, 0xA3, 0xB8); strokeWidth = 0.6f }
        private val fill = Paint().apply { color = Color.rgb(0xD9, 0xEC, 0xF8) }

        private fun paint(size: Float, bold: Boolean = false, color: Int = Color.rgb(0x14, 0x20, 0x2E)) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(inter, if (bold) Typeface.BOLD else Typeface.NORMAL)
            textSize = size
            this.color = color
        }

        private fun styled(text: String, forceBold: Boolean = false): CharSequence {
            val sb = SpannableStringBuilder()
            for (s in inlineSpans(text, forceBold)) {
                val start = sb.length
                sb.append(s.text)
                if (s.bold) sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, 0)
            }
            return sb
        }

        private fun layout(text: CharSequence, p: TextPaint, w: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL) =
            StaticLayout.Builder.obtain(text, 0, text.length, p, w).setAlignment(align).setLineSpacing(1.5f, 1.12f).build()

        private fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
            canvas = page!!.canvas
            y = margin
            val foot = paint(8f, color = Color.rgb(0x5F, 0x6B, 0x7A))
            canvas!!.drawText("Dibuat dengan Notulen AI · halaman $pageNo", margin, pageH - 24f, foot)
        }

        private fun ensure(h: Float) {
            if (page == null || y + h > pageH - margin) newPage()
        }

        private fun draw(l: StaticLayout, x: Float, gapAfter: Float) {
            ensure(l.height.toFloat())
            canvas!!.save()
            canvas!!.translate(x, y)
            l.draw(canvas!!)
            canvas!!.restore()
            y += l.height + gapAfter
        }

        fun render(blocks: List<MdBlock>, out: File) {
            newPage()
            for (b in blocks) when (b) {
                is MdBlock.Heading -> {
                    val (size, align) = when (b.level) {
                        1 -> 17f to Layout.Alignment.ALIGN_CENTER
                        2 -> 13f to Layout.Alignment.ALIGN_NORMAL
                        else -> 11.5f to Layout.Alignment.ALIGN_NORMAL
                    }
                    y += if (b.level <= 2) 8f else 4f
                    draw(layout(styled(b.text, true), paint(size, true, if (b.level <= 2) navy else Color.BLACK), width, align), margin, 5f)
                }
                is MdBlock.Paragraph -> draw(layout(styled(b.text), paint(10.5f), width), margin, 6f)
                is MdBlock.ListItem -> {
                    val indent = 14f + 14f * b.level.coerceAtMost(4)
                    val l = layout(styled(b.text), paint(10.5f), (width - indent - 4).toInt())
                    ensure(l.height.toFloat())
                    canvas!!.drawText(b.marker, margin + indent - 14f, y + 10.5f, paint(10.5f))
                    draw(l, margin + indent, 3f)
                }
                is MdBlock.Table -> table(b.rows)
            }
            page?.let { doc.finishPage(it) }
            out.outputStream().use { doc.writeTo(it) }
            doc.close()
        }

        private fun table(rows: List<List<String>>) {
            val cols = rows.maxOf { it.size }.coerceAtLeast(1)
            val weights = (0 until cols).map { c -> rows.maxOf { it.getOrElse(c) { "" }.length }.coerceIn(3, 50).toFloat() }
            val sum = weights.sum()
            val widths = weights.map { (it / sum * width).coerceAtLeast(40f) }
            val scale = width / widths.sum()
            val w = widths.map { it * scale }
            val pad = 4f
            y += 2f
            rows.forEachIndexed { r, row ->
                val header = r == 0 && rows.size > 1
                val layouts = (0 until cols).map { c ->
                    layout(styled(row.getOrElse(c) { "" }, header), paint(9.5f, header), (w[c] - 2 * pad).toInt().coerceAtLeast(10))
                }
                val h = layouts.maxOf { it.height } + 2 * pad
                ensure(h)
                val cv = canvas!!
                if (header) cv.drawRect(margin, y, margin + width, y + h, fill)
                var x = margin
                for (c in 0 until cols) {
                    cv.save()
                    cv.translate(x + pad, y + pad)
                    layouts[c].draw(cv)
                    cv.restore()
                    x += w[c]
                }
                cv.drawLine(margin, y + h, margin + width, y + h, line)
                if (r == 0) cv.drawLine(margin, y, margin + width, y, line)
                y += h
            }
            y += 8f
        }
    }
}
