package com.geochem.notulen

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class MeetingActivity : AppCompatActivity() {

    private lateinit var store: MeetingStore
    private lateinit var meeting: Meeting

    private lateinit var tvInfo: TextView
    private lateinit var tvMarks: TextView
    private lateinit var btnPlay: Button
    private lateinit var seek: SeekBar
    private lateinit var tvPos: TextView
    private lateinit var btnProcess: Button
    private lateinit var btnRedoMom: Button
    private lateinit var progress: ProgressBar
    private lateinit var tvProgress: TextView
    private lateinit var btnTabMom: Button
    private lateinit var btnTabTranscript: Button
    private lateinit var etContent: EditText

    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var showingMom = true
    private var dirty = false
    private var loadingText = false
    private var busy = false

    private val seekUpdater = object : Runnable {
        override fun run() {
            val p = player ?: return
            seek.progress = p.currentPosition
            tvPos.text = formatDuration(p.currentPosition.toLong())
            if (p.isPlaying) handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_meeting)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        store = MeetingStore(this)
        val id = intent.getStringExtra(EXTRA_ID)
        val loaded = if (id != null) store.load(id) else null
        if (loaded == null) {
            Toast.makeText(this, "Data rapat tidak ditemukan.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        meeting = loaded

        tvInfo = findViewById(R.id.tvInfo)
        tvMarks = findViewById(R.id.tvMarks)
        btnPlay = findViewById(R.id.btnPlay)
        seek = findViewById(R.id.seek)
        tvPos = findViewById(R.id.tvPos)
        btnProcess = findViewById(R.id.btnProcess)
        btnRedoMom = findViewById(R.id.btnRedoMom)
        progress = findViewById(R.id.progress)
        tvProgress = findViewById(R.id.tvProgress)
        btnTabMom = findViewById(R.id.btnTabMom)
        btnTabTranscript = findViewById(R.id.btnTabTranscript)
        etContent = findViewById(R.id.etContent)

        etContent.doAfterTextChanged { if (!loadingText) dirty = true }

        btnPlay.setOnClickListener { togglePlay() }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                if (fromUser) {
                    player?.seekTo(value)
                    tvPos.text = formatDuration(value.toLong())
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        btnProcess.setOnClickListener {
            if (store.momFile(meeting.id).exists()) {
                AlertDialog.Builder(this)
                    .setTitle("Proses ulang?")
                    .setMessage("Transkrip dan notulen yang ada akan diganti dengan hasil baru.")
                    .setPositiveButton("Proses ulang") { _, _ -> process(onlyMinutes = false) }
                    .setNegativeButton("Batal", null)
                    .show()
            } else {
                process(onlyMinutes = false)
            }
        }
        btnRedoMom.setOnClickListener { process(onlyMinutes = true) }
        btnTabMom.setOnClickListener { switchTab(true) }
        btnTabTranscript.setOnClickListener { switchTab(false) }
        findViewById<Button>(R.id.btnSave).setOnClickListener {
            saveIfDirty(force = true)
            Toast.makeText(this, "Tersimpan", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnDocx).setOnClickListener {
            val f = exportDocx() ?: return@setOnClickListener
            shareFiles(listOf(f), WORD_MIME, null, "Notulen: ${meeting.title}")
        }
        findViewById<Button>(R.id.btnDrive).setOnClickListener { saveToDrive() }
        findViewById<Button>(R.id.btnShareText).setOnClickListener { shareText() }
        findViewById<Button>(R.id.btnShareAudio).setOnClickListener {
            val audio = store.audio(meeting)
            if (!audio.exists()) {
                Toast.makeText(this, "File rekaman tidak ada.", Toast.LENGTH_SHORT).show()
            } else {
                shareFiles(listOf(audio), meeting.audioMime.ifEmpty { "audio/*" }, null, "Rekaman: ${meeting.title}")
            }
        }

        renderInfo()
        loadContent()
        updateButtons()
    }

    override fun onStop() {
        super.onStop()
        saveIfDirty()
        player?.let {
            if (it.isPlaying) {
                it.pause()
                btnPlay.text = "▶ Putar"
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        super.onDestroy()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    // ---------- Tampilan ----------

    private fun renderInfo() {
        title = meeting.title.ifBlank { "Rapat" }
        val lines = mutableListOf<String>()
        lines.add("📅 ${longDate(meeting.date)}, ${meeting.startTime} WIB")
        lines.add("⏱ Durasi ${formatDuration(meeting.durationMs)}")
        if (meeting.location.isNotBlank()) lines.add("📍 ${meeting.location}")
        if (meeting.participants.isNotBlank()) lines.add("👥 ${meeting.participants}")
        if (meeting.agenda.isNotBlank()) lines.add("📝 ${meeting.agenda}")
        tvInfo.text = lines.joinToString("\n")
        tvMarks.text = if (meeting.marks.isEmpty()) "" else
            "Catatan notulis:\n" + meeting.marks.joinToString("\n") { "★ [${formatDuration(it.atMs)}] ${it.text}" }
        tvMarks.visibility = if (meeting.marks.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun switchTab(mom: Boolean) {
        if (mom == showingMom) return
        saveIfDirty()
        showingMom = mom
        loadContent()
    }

    private fun loadContent() {
        val f = if (showingMom) store.momFile(meeting.id) else store.transcriptFile(meeting.id)
        loadingText = true
        etContent.setText(if (f.exists()) f.readText() else "")
        loadingText = false
        dirty = false
        etContent.hint = if (showingMom)
            "Notulen belum dibuat. Tekan \"Proses dengan AI\"."
        else
            "Transkrip belum dibuat. Tekan \"Proses dengan AI\"."
        btnTabMom.alpha = if (showingMom) 1f else 0.45f
        btnTabTranscript.alpha = if (showingMom) 0.45f else 1f
    }

    private fun saveIfDirty(force: Boolean = false) {
        if (!dirty && !force) return
        val f = if (showingMom) store.momFile(meeting.id) else store.transcriptFile(meeting.id)
        val text = etContent.text.toString()
        if (text.isBlank() && !f.exists()) return
        f.writeText(text)
        dirty = false
    }

    private fun updateButtons() {
        val hasTranscript = store.transcriptFile(meeting.id).exists()
        btnProcess.isEnabled = !busy
        btnRedoMom.isEnabled = !busy && hasTranscript
        btnRedoMom.visibility = if (hasTranscript) View.VISIBLE else View.GONE
    }

    private fun setBusy(b: Boolean, message: String = "") {
        busy = b
        progress.visibility = if (b) View.VISIBLE else View.GONE
        tvProgress.visibility = if (b) View.VISIBLE else View.GONE
        tvProgress.text = message
        if (b) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        updateButtons()
    }

    private fun status(message: String) {
        tvProgress.text = message
    }

    // ---------- Pemutar audio ----------

    private fun togglePlay() {
        val audio = store.audio(meeting)
        if (!audio.exists()) {
            Toast.makeText(this, "File rekaman tidak ditemukan.", Toast.LENGTH_SHORT).show()
            return
        }
        var p = player
        if (p == null) {
            try {
                val mp = MediaPlayer()
                mp.setDataSource(audio.absolutePath)
                mp.prepare()
                mp.setOnCompletionListener { btnPlay.text = "▶ Putar" }
                seek.max = mp.duration.coerceAtLeast(0)
                player = mp
                p = mp
            } catch (e: Exception) {
                Toast.makeText(this, "Rekaman tidak bisa diputar: ${e.message}", Toast.LENGTH_LONG).show()
                return
            }
        }
        if (p.isPlaying) {
            p.pause()
            btnPlay.text = "▶ Putar"
        } else {
            p.start()
            btnPlay.text = "⏸ Jeda"
            handler.post(seekUpdater)
        }
    }

    // ---------- Proses AI ----------

    private fun process(onlyMinutes: Boolean) {
        if (busy) return
        val key = Prefs.apiKey(this)
        if (key.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("API key belum diisi")
                .setMessage("Isi API key Gemini di Pengaturan terlebih dahulu.")
                .setPositiveButton("Buka Pengaturan") { _, _ ->
                    startActivity(Intent(this, SettingsActivity::class.java))
                }
                .setNegativeButton("Batal", null)
                .show()
            return
        }
        saveIfDirty()
        val model = Prefs.model(this)
        val company = Prefs.company(this)
        val notulis = Prefs.notulis(this)
        val english = Prefs.english(this)
        val glossary = Prefs.glossary(this)

        setBusy(true, "Menyiapkan…")
        lifecycleScope.launch {
            try {
                val client = GeminiClient(key, model)
                val transcript: String
                if (onlyMinutes) {
                    val tf = store.transcriptFile(meeting.id)
                    if (!tf.exists() || tf.readText().isBlank()) throw GeminiException("Transkrip belum ada.")
                    transcript = tf.readText()
                } else {
                    val audio = store.audio(meeting)
                    if (!audio.exists() || audio.length() == 0L) throw GeminiException("File rekaman tidak ditemukan atau kosong.")
                    val mb = audio.length() / 1_048_576.0
                    status(String.format(Locale.US, "Mengunggah rekaman (%.1f MB)…", mb))
                    val mime = normalizeAudioMime(meeting.audioMime, audio.name)
                    val uploaded = withContext(Dispatchers.IO) {
                        client.uploadFile(audio, mime) { pct ->
                            runOnUiThread { status("Mengunggah rekaman… $pct%") }
                        }
                    }
                    status("Gemini sedang membaca audio…")
                    withContext(Dispatchers.IO) { client.waitUntilActive(uploaded.name) }
                    status("Mentranskrip rekaman… Bisa beberapa menit untuk rapat panjang. Jangan tutup aplikasi.")
                    transcript = withContext(Dispatchers.IO) {
                        client.generateWithFile(Prompts.transcription(meeting, glossary), uploaded)
                    }
                    store.transcriptFile(meeting.id).writeText(transcript)
                    withContext(Dispatchers.IO) { client.deleteFile(uploaded.name) }
                }

                status("Menyusun notulen…")
                val mom = withContext(Dispatchers.IO) {
                    client.generateText(Prompts.minutes(meeting, transcript, company, notulis, english))
                }
                store.momFile(meeting.id).writeText(stripCodeFence(mom))
                showingMom = true
                loadContent()
                Toast.makeText(this@MeetingActivity, "Notulen selesai dibuat ✓", Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isFinishing && !isDestroyed) {
                    // Tampilkan transkrip bila sudah sempat dibuat
                    loadContent()
                    AlertDialog.Builder(this@MeetingActivity)
                        .setTitle("Proses gagal")
                        .setMessage(friendlyError(e))
                        .setPositiveButton("OK", null)
                        .show()
                }
            } finally {
                if (!isDestroyed) setBusy(false)
            }
        }
    }

    /** Buang pembungkus ```markdown ... ``` bila model menambahkannya. */
    private fun stripCodeFence(s: String): String {
        var t = s.trim()
        if (t.startsWith("```")) {
            t = t.substringAfter('\n', "")
            if (t.trimEnd().endsWith("```")) t = t.trimEnd().removeSuffix("```")
        }
        return t.trim()
    }

    // ---------- Ekspor & bagikan ----------

    private fun exportDir(): File = File(cacheDir, "export").apply { mkdirs() }

    private fun baseName(): String = safeFileName("${meeting.title} ${meeting.date}")

    private fun exportDocx(): File? {
        saveIfDirty()
        val mom = store.momFile(meeting.id)
        if (!mom.exists() || mom.readText().isBlank()) {
            Toast.makeText(this, "Notulen belum dibuat.", Toast.LENGTH_SHORT).show()
            return null
        }
        return try {
            val out = File(exportDir(), "Notulen ${baseName()}.docx")
            DocxWriter.write(mom.readText(), out)
            out
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal membuat file Word: ${e.message}", Toast.LENGTH_LONG).show()
            null
        }
    }

    private fun saveToDrive() {
        saveIfDirty()
        val files = mutableListOf<File>()
        exportDocx()?.let { files.add(it) } ?: return
        val tf = store.transcriptFile(meeting.id)
        if (tf.exists()) {
            val t = File(exportDir(), "Transkrip ${baseName()}.txt")
            tf.copyTo(t, overwrite = true)
            files.add(t)
        }
        val audio = store.audio(meeting)
        if (audio.exists()) {
            val a = File(exportDir(), "Rekaman ${baseName()}.${audio.extension}")
            audio.copyTo(a, overwrite = true)
            files.add(a)
        }
        shareFiles(files, "*/*", DRIVE_PACKAGE, "Notulen: ${meeting.title}")
    }

    private fun shareText() {
        saveIfDirty()
        val mom = store.momFile(meeting.id)
        if (!mom.exists()) {
            Toast.makeText(this, "Notulen belum dibuat.", Toast.LENGTH_SHORT).show()
            return
        }
        val i = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Notulen: ${meeting.title}")
            .putExtra(Intent.EXTRA_TEXT, markdownToChat(mom.readText()))
        startActivity(Intent.createChooser(i, "Kirim notulen lewat…"))
    }

    private fun shareFiles(files: List<File>, mime: String, targetPackage: String?, subject: String) {
        val authority = "$packageName.files"
        val uris = ArrayList<Uri>()
        for (f in files) uris.add(FileProvider.getUriForFile(this, authority, f))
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
                startActivity(i)
                return
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, "Aplikasi Google Drive tidak ditemukan. Pilih tujuan lain.", Toast.LENGTH_LONG).show()
                i.setPackage(null)
            }
        }
        startActivity(Intent.createChooser(i, "Simpan / bagikan ke…"))
    }

    // ---------- Menu ----------

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_meeting, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_edit_info -> {
                editInfo()
                return true
            }
            R.id.action_delete -> {
                AlertDialog.Builder(this)
                    .setTitle("Hapus rapat ini?")
                    .setMessage("Rekaman, transkrip, dan notulen di HP ini akan dihapus permanen. File yang sudah disimpan ke Google Drive tidak ikut terhapus.")
                    .setPositiveButton("Hapus") { _, _ ->
                        player?.release()
                        player = null
                        store.delete(meeting.id)
                        finish()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
                return true
            }
        }
        return super.onOptionsItemSelected(item)
    }

    private fun editInfo() {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        fun field(hint: String, value: String, multi: Boolean = false): EditText {
            val e = EditText(this)
            e.hint = hint
            e.setText(value)
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                (if (multi) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
            box.addView(e)
            return e
        }
        val eTitle = field("Judul rapat", meeting.title)
        val eDate = field("Tanggal (yyyy-mm-dd)", meeting.date)
        val eTime = field("Jam mulai (hh:mm)", meeting.startTime)
        val eLoc = field("Tempat", meeting.location)
        val ePart = field("Peserta (pisahkan dengan koma)", meeting.participants, multi = true)
        val eAgenda = field("Agenda", meeting.agenda, multi = true)

        AlertDialog.Builder(this)
            .setTitle("Info rapat")
            .setView(box)
            .setPositiveButton("Simpan") { _, _ ->
                meeting.title = eTitle.text.toString().trim()
                meeting.date = eDate.text.toString().trim()
                meeting.startTime = eTime.text.toString().trim()
                meeting.location = eLoc.text.toString().trim()
                meeting.participants = ePart.text.toString().trim()
                meeting.agenda = eAgenda.text.toString().trim()
                store.save(meeting)
                renderInfo()
                if (store.transcriptFile(meeting.id).exists()) {
                    Toast.makeText(this, "Tekan \"Susun ulang notulen\" agar info baru masuk ke notulen.", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    companion object {
        private const val WORD_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        private const val DRIVE_PACKAGE = "com.google.android.apps.docs"
    }
}
