package com.geochem.notulen

import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var store: MeetingStore
    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var tvKeyWarning: TextView
    private lateinit var btnRecording: Button

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importAudio(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = MeetingStore(this)

        listView = findViewById(R.id.listMeetings)
        tvEmpty = findViewById(R.id.tvEmpty)
        tvKeyWarning = findViewById(R.id.tvKeyWarning)
        btnRecording = findViewById(R.id.btnRecording)

        findViewById<Button>(R.id.btnNew).setOnClickListener { openRecorder() }
        btnRecording.setOnClickListener { openRecorder() }
        findViewById<Button>(R.id.btnImport).setOnClickListener {
            importLauncher.launch(arrayOf("audio/*"))
        }
        tvKeyWarning.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        listView.setOnItemClickListener { parent, _, position, _ ->
            val m = parent.getItemAtPosition(position) as Meeting
            if (RecorderService.isRecording && RecorderService.currentMeetingId == m.id) {
                openRecorder()
            } else {
                startActivity(Intent(this, MeetingActivity::class.java).putExtra(EXTRA_ID, m.id))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun openRecorder() {
        val i = Intent(this, RecordActivity::class.java)
        RecorderService.currentMeetingId?.let { i.putExtra(EXTRA_ID, it) }
        startActivity(i)
    }

    private fun refresh() {
        val meetings = store.list()
        tvEmpty.visibility = if (meetings.isEmpty()) View.VISIBLE else View.GONE
        tvKeyWarning.visibility = if (Prefs.apiKey(this).isEmpty()) View.VISIBLE else View.GONE
        btnRecording.visibility = if (RecorderService.isRecording) View.VISIBLE else View.GONE
        listView.adapter = MeetingAdapter(meetings)
    }

    private inner class MeetingAdapter(items: List<Meeting>) :
        ArrayAdapter<Meeting>(this@MainActivity, android.R.layout.simple_list_item_2, android.R.id.text1, items) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getView(position, convertView, parent)
            val m = getItem(position) ?: return v
            val t1 = v.findViewById<TextView>(android.R.id.text1)
            val t2 = v.findViewById<TextView>(android.R.id.text2)
            t1.text = m.title.ifBlank { "(tanpa judul)" }
            val status = when {
                RecorderService.isRecording && RecorderService.currentMeetingId == m.id -> "● sedang direkam"
                store.momFile(m.id).exists() -> "✓ notulen siap"
                store.transcriptFile(m.id).exists() -> "transkrip siap"
                else -> "belum diproses"
            }
            t2.text = "${longDate(m.date)} · ${m.startTime} · ${formatDuration(m.durationMs)} · $status"
            return v
        }
    }

    private fun importAudio(uri: Uri) {
        Toast.makeText(this, "Mengimpor audio…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            try {
                val id = withContext(Dispatchers.IO) { copyAudio(uri) }
                startActivity(Intent(this@MainActivity, MeetingActivity::class.java).putExtra(EXTRA_ID, id))
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Gagal mengimpor: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun copyAudio(uri: Uri): String {
        var displayName = "audio"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) displayName = c.getString(0) ?: displayName
        }
        val mimeRaw = contentResolver.getType(uri) ?: ""
        val mime = normalizeAudioMime(mimeRaw, displayName)
        var ext = displayName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty() || ext.length > 5) ext = extensionForMime(mime)

        val m = Meeting.createNow()
        m.title = displayName.substringBeforeLast('.').ifBlank { "Rapat impor" }
        m.audioFile = "rekaman.$ext"
        m.audioMime = mime
        val dest = File(store.folder(m.id), m.audioFile)
        val input = contentResolver.openInputStream(uri) ?: throw IllegalStateException("File tidak bisa dibuka")
        input.use { inp -> FileOutputStream(dest).use { out -> inp.copyTo(out) } }

        try {
            val r = MediaMetadataRetriever()
            r.setDataSource(dest.absolutePath)
            m.durationMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            r.release()
        } catch (e: Exception) {
            // durasi tidak terbaca: tidak masalah
        }
        store.save(m)
        return m.id
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_settings) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
