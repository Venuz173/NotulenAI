package com.geochem.notulen

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordActivity : AppCompatActivity() {

    private lateinit var store: MeetingStore
    private var meeting: Meeting? = null

    private lateinit var tvTimer: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvMarks: TextView
    private lateinit var btnStart: Button
    private lateinit var btnPause: Button
    private lateinit var btnStop: Button
    private lateinit var btnMark: Button
    private lateinit var etMark: EditText
    private lateinit var etTitle: EditText
    private lateinit var etLocation: EditText
    private lateinit var etParticipants: EditText
    private lateinit var etAgenda: EditText

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refreshUi()
            handler.postDelayed(this, 500)
        }
    }

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val micOk = result[Manifest.permission.RECORD_AUDIO] == true || hasMicPermission()
            if (micOk) startRecording()
            else Toast.makeText(this, "Izin mikrofon diperlukan untuk merekam.", Toast.LENGTH_LONG).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_record)
        title = "Rekam Rapat"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        store = MeetingStore(this)

        tvTimer = findViewById(R.id.tvTimer)
        tvStatus = findViewById(R.id.tvStatus)
        tvMarks = findViewById(R.id.tvMarks)
        btnStart = findViewById(R.id.btnStart)
        btnPause = findViewById(R.id.btnPause)
        btnStop = findViewById(R.id.btnStop)
        btnMark = findViewById(R.id.btnMark)
        etMark = findViewById(R.id.etMark)
        etTitle = findViewById(R.id.etTitle)
        etLocation = findViewById(R.id.etLocation)
        etParticipants = findViewById(R.id.etParticipants)
        etAgenda = findViewById(R.id.etAgenda)

        attachToRunningRecording(intent)

        btnStart.setOnClickListener { requestAndStart() }
        btnPause.setOnClickListener {
            val action = if (RecorderService.isPaused) RecorderService.ACTION_RESUME else RecorderService.ACTION_PAUSE
            startService(Intent(this, RecorderService::class.java).setAction(action))
        }
        btnStop.setOnClickListener { confirmStop() }
        btnMark.setOnClickListener { addMark() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        attachToRunningRecording(intent)
    }

    /** Bila dibuka dari notifikasi saat rekaman berjalan, tampilkan rapat yang sedang direkam. */
    private fun attachToRunningRecording(intent: Intent?) {
        val runningId = RecorderService.currentMeetingId
        val id = intent?.getStringExtra(EXTRA_ID) ?: runningId
        if (RecorderService.isRecording && id != null && id == runningId) {
            val m = store.load(id) ?: return
            meeting = m
            etTitle.setText(m.title)
            etLocation.setText(m.location)
            etParticipants.setText(m.participants)
            etAgenda.setText(m.agenda)
            renderMarks()
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
        saveFields()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestAndStart() {
        val needed = mutableListOf<String>()
        if (!hasMicPermission()) needed.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) startRecording() else permLauncher.launch(needed.toTypedArray())
    }

    private fun startRecording() {
        if (RecorderService.isRecording) return
        val m = Meeting.createNow()
        m.audioFile = "rekaman.aac"
        m.audioMime = "audio/aac"
        readFields(m)
        if (m.title.isBlank()) {
            m.title = "Rapat " + SimpleDateFormat("dd-MM-yyyy HH.mm", Locale.US).format(Date())
            etTitle.setText(m.title)
        }
        store.save(m)
        meeting = m
        val path = File(store.folder(m.id), m.audioFile).absolutePath
        val i = Intent(this, RecorderService::class.java)
            .setAction(RecorderService.ACTION_START)
            .putExtra(RecorderService.EXTRA_PATH, path)
            .putExtra(EXTRA_ID, m.id)
        ContextCompat.startForegroundService(this, i)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.postDelayed({ window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }, 5000)
    }

    private fun confirmStop() {
        AlertDialog.Builder(this)
            .setTitle("Akhiri rekaman?")
            .setMessage("Rekaman akan disimpan, lalu Anda bisa memprosesnya menjadi notulen.")
            .setPositiveButton("Akhiri & simpan") { _, _ -> stopRecording() }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun stopRecording() {
        val m = meeting ?: store.load(RecorderService.currentMeetingId ?: "")
        val duration = RecorderService.elapsedMs()
        startService(Intent(this, RecorderService::class.java).setAction(RecorderService.ACTION_STOP))
        if (m == null) {
            finish()
            return
        }
        m.durationMs = duration
        readFields(m)
        store.save(m)
        btnStop.isEnabled = false
        tvStatus.text = "Menyimpan rekaman…"
        handler.postDelayed({
            startActivity(Intent(this, MeetingActivity::class.java).putExtra(EXTRA_ID, m.id))
            finish()
        }, 800)
    }

    private fun addMark() {
        val m = meeting
        if (m == null || !RecorderService.isRecording) {
            Toast.makeText(this, "Mulai rekam dulu.", Toast.LENGTH_SHORT).show()
            return
        }
        val text = etMark.text.toString().trim().ifEmpty { "Momen penting" }
        m.marks.add(Mark(RecorderService.elapsedMs(), text))
        etMark.setText("")
        readFields(m)
        store.save(m)
        renderMarks()
        Toast.makeText(this, "Tercatat pada ${formatDuration(RecorderService.elapsedMs())}", Toast.LENGTH_SHORT).show()
    }

    private fun renderMarks() {
        val m = meeting ?: return
        tvMarks.text = m.marks.joinToString("\n") { "★ [${formatDuration(it.atMs)}] ${it.text}" }
    }

    private fun readFields(m: Meeting) {
        m.title = etTitle.text.toString().trim().ifEmpty { m.title }
        m.location = etLocation.text.toString().trim()
        m.participants = etParticipants.text.toString().trim()
        m.agenda = etAgenda.text.toString().trim()
    }

    private fun saveFields() {
        val m = meeting ?: return
        if (store.load(m.id) == null) return
        readFields(m)
        store.save(m)
    }

    private fun refreshUi() {
        val rec = RecorderService.isRecording
        val paused = RecorderService.isPaused
        tvTimer.text = formatDuration(if (rec) RecorderService.elapsedMs() else 0L)
        btnStart.isEnabled = !rec
        btnPause.isEnabled = rec
        btnStop.isEnabled = rec
        btnMark.isEnabled = rec
        btnPause.text = if (paused) "▶  Lanjut" else "⏸  Jeda"
        val err = RecorderService.lastError
        tvStatus.text = when {
            err != null && !rec -> "Gagal merekam: $err"
            rec && paused -> "Rekaman dijeda"
            rec -> "● Sedang merekam (tetap jalan walau layar mati)"
            else -> "Siap merekam"
        }
        tvStatus.setTextColor(
            ContextCompat.getColor(this, if (rec && !paused) R.color.rec_red else R.color.muted)
        )
    }
}
