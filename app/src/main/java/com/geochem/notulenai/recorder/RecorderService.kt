package com.geochem.notulenai.recorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.geochem.notulenai.MainActivity
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.R
import com.geochem.notulenai.core.AiJson
import com.geochem.notulenai.core.Dictionary
import com.geochem.notulenai.core.GeminiClient
import com.geochem.notulenai.core.GeminiException
import com.geochem.notulenai.core.InlineAudio
import com.geochem.notulenai.core.LevelAnalyzer
import com.geochem.notulenai.core.LiveChunk
import com.geochem.notulenai.core.MeetingLanguage
import com.geochem.notulenai.core.Prompts
import com.geochem.notulenai.core.SoundWarning
import com.geochem.notulenai.core.measurePcm16
import com.geochem.notulenai.core.pcm16ToWav
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File

/** Keadaan rekaman yang diamati layar Rekam dan Beranda. */
data class RecorderSnapshot(
    val recording: Boolean = false,
    val paused: Boolean = false,
    val meetingId: String? = null,
    val elapsedMs: Long = 0,
    val meter: Float = 0f,
    val warning: SoundWarning = SoundWarning.NONE,
    val liveEnabled: Boolean = false,
    val live: List<LiveChunk> = emptyList(),
    val liveStatus: String = "",
    val liveSending: Boolean = false,
    val error: String? = null,
    /** Diisi setelah rekaman selesai disimpan. */
    val finishedId: String? = null,
)

object RecorderState {
    val state = MutableStateFlow(RecorderSnapshot())
}

/**
 * Layanan latar depan (foreground service) agar rekaman tetap berjalan
 * walau layar mati atau pengguna membuka aplikasi lain.
 * Rekaman tidak pernah bergantung pada internet: teks langsung boleh gagal, rekaman jalan terus.
 */
class RecorderService : Service() {

    companion object {
        const val ACTION_START = "com.geochem.notulenai.START"
        const val ACTION_PAUSE = "com.geochem.notulenai.PAUSE"
        const val ACTION_RESUME = "com.geochem.notulenai.RESUME"
        const val ACTION_STOP = "com.geochem.notulenai.STOP"
        const val ACTION_LIVE = "com.geochem.notulenai.LIVE"
        const val EXTRA_ID = "meeting_id"
        const val EXTRA_LIVE = "live"
        const val EXTRA_LANGUAGE = "language"
        private const val CHANNEL_ID = "rekam_rapat"
        private const val NOTIF_ID = 1001
        private const val LIVE_CHUNK_BYTES = AacRecorder.SAMPLE_RATE * 2 * 30 // 30 detik

        fun send(context: Context, action: String, build: Intent.() -> Unit = {}) {
            val i = Intent(context, RecorderService::class.java).setAction(action).apply(build)
            if (action == ACTION_START) ContextCompat.startForegroundService(context, i) else context.startService(i)
        }
    }

    private val app get() = application as NotulenApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var recorder: AacRecorder? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var meetingId: String? = null
    private var language = MeetingLanguage.INDONESIAN

    private val analyzer = LevelAnalyzer()
    private val levels = ByteArrayOutputStream()
    private val liveBuffer = ByteArrayOutputStream()
    private var liveBufferStartMs = 0L
    private var liveModel = GeminiClient.LIVE_MODEL
    private var lastUiUpdate = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val id = intent.getStringExtra(EXTRA_ID)
                if (id == null) stopSelf() else {
                    language = runCatching { MeetingLanguage.valueOf(intent.getStringExtra(EXTRA_LANGUAGE) ?: "") }
                        .getOrDefault(MeetingLanguage.INDONESIAN)
                    startRecording(id, intent.getBooleanExtra(EXTRA_LIVE, false))
                }
            }
            ACTION_PAUSE -> setPaused(true)
            ACTION_RESUME -> setPaused(false)
            ACTION_STOP -> stopRecording()
            ACTION_LIVE -> RecorderState.state.update {
                it.copy(liveEnabled = intent.getBooleanExtra(EXTRA_LIVE, false), liveStatus = "")
            }
        }
        return START_NOT_STICKY
    }

    private fun startRecording(id: String, live: Boolean) {
        if (recorder != null) return
        meetingId = id
        createChannel()
        val notification = buildNotification("Sedang merekam rapat…", paused = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        val meeting = app.repo.load(id)
        if (meeting == null) {
            stopSelf()
            return
        }
        val file = File(app.repo.audioPath(meeting).toString())
        RecorderState.state.value = RecorderSnapshot(recording = true, meetingId = id, liveEnabled = live)
        try {
            val r = AacRecorder(file, ::onPcm) { err ->
                RecorderState.state.update { it.copy(error = "Rekaman terhenti: $err") }
            }
            r.start()
            recorder = r
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NotulenAI:rekam").apply {
                setReferenceCounted(false)
                acquire(10 * 60 * 60 * 1000L)
            }
        } catch (e: Exception) {
            RecorderState.state.value = RecorderSnapshot(error = e.message ?: "Gagal memulai rekaman.")
            recorder = null
            meetingId = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /** Dipanggil dari utas perekam tiap 100 ms. */
    private fun onPcm(pcm: ByteArray, length: Int) {
        val r = recorder ?: return
        val level = measurePcm16(pcm, length)
        analyzer.feed(level)
        levels.write(LevelAnalyzer.toByte(level).toInt())
        val elapsed = r.samples * 1000 / AacRecorder.SAMPLE_RATE

        if (liveBuffer.size() == 0) liveBufferStartMs = elapsed - length * 1000L / (AacRecorder.SAMPLE_RATE * 2)
        liveBuffer.write(pcm, 0, length)
        if (liveBuffer.size() >= LIVE_CHUNK_BYTES) {
            val chunk = liveBuffer.toByteArray()
            val start = liveBufferStartMs
            liveBuffer.reset()
            if (RecorderState.state.value.liveEnabled) sendLive(chunk, start)
        }

        val now = System.currentTimeMillis()
        if (now - lastUiUpdate >= 100) {
            lastUiUpdate = now
            RecorderState.state.update { it.copy(elapsedMs = elapsed, meter = analyzer.meter, warning = analyzer.warning) }
        }
    }

    private fun sendLive(pcm: ByteArray, startMs: Long) {
        val key = app.settings.apiKey
        if (key.isEmpty()) {
            RecorderState.state.update { it.copy(liveStatus = "Isi API key Gemini di Pengaturan untuk memakai teks langsung.") }
            return
        }
        scope.launch {
            RecorderState.state.update { it.copy(liveSending = true) }
            try {
                val dict = Dictionary.promptTerms(app.repo.loadDictionary(), 80)
                val text = app.gemini().generate(
                    Prompts.liveChunk(language, dict),
                    inline = InlineAudio(pcm16ToWav(pcm, AacRecorder.SAMPLE_RATE), "audio/wav"),
                    jsonOutput = true,
                    modelOverride = liveModel,
                    retries = 1,
                )
                addLive(AiJson.liveChunk(text, startMs), "")
            } catch (e: GeminiException) {
                when (e.status) {
                    404 -> {
                        // Model ringan tidak tersedia untuk API key ini: pakai model utama.
                        liveModel = app.settings.model
                        addLive(LiveChunk(startMs, "", unclear = true, note = "Belum terkirim"), "Model teks langsung diganti ke ${app.settings.model}.")
                    }
                    429 -> RecorderState.state.update {
                        it.copy(liveEnabled = false, liveStatus = "Kuota Gemini untuk teks langsung habis, jadi teks langsung dimatikan. Rekaman tetap berjalan.")
                    }
                    else -> addLive(LiveChunk(startMs, "", unclear = true, note = "Tidak terkirim"), e.message?.lineSequence()?.firstOrNull().orEmpty())
                }
            } catch (e: Exception) {
                addLive(
                    LiveChunk(startMs, "", unclear = true, note = "Tidak terkirim"),
                    "Teks langsung terputus (internet?). Rekaman tetap berjalan.",
                )
            } finally {
                RecorderState.state.update { it.copy(liveSending = false) }
            }
        }
    }

    private fun addLive(chunk: LiveChunk, status: String) {
        val id = meetingId ?: RecorderState.state.value.meetingId ?: return
        RecorderState.state.update { s ->
            s.copy(live = (s.live + chunk).sortedBy { it.startMs }, liveStatus = status)
        }
        runCatching { app.repo.writeLive(id, RecorderState.state.value.live) }
    }

    private fun setPaused(p: Boolean) {
        val r = recorder ?: return
        r.paused = p
        RecorderState.state.update { it.copy(paused = p) }
        updateNotification(if (p) "Rekaman dijeda" else "Sedang merekam rapat…", p)
    }

    private fun stopRecording() {
        val r = recorder
        val id = meetingId
        recorder = null
        r?.stop()
        if (id != null && r != null) {
            val durationMs = r.samples * 1000 / AacRecorder.SAMPLE_RATE
            runCatching {
                app.repo.load(id)?.let { app.repo.save(it.copy(durationMs = durationMs)) }
                app.repo.writeLevels(id, levels.toByteArray())
                val live = RecorderState.state.value.live
                if (live.isNotEmpty()) app.repo.writeLive(id, live)
            }
            app.notifyChanged()
        }
        RecorderState.state.value = RecorderSnapshot(finishedId = id)
        meetingId = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (recorder != null) stopRecording()
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(CHANNEL_ID, "Rekaman rapat", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Tampil selama rapat direkam"
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String, paused: Boolean): Notification {
        val open = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_RECORDER)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val toggle = Intent(this, RecorderService::class.java).setAction(if (paused) ACTION_RESUME else ACTION_PAUSE)
        val togglePi = PendingIntent.getService(this, 1, toggle, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF176DB5.toInt())
            .setContentTitle("Notulen AI")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .addAction(0, if (paused) "Lanjutkan" else "Jeda", togglePi)
            .build()
    }

    private fun updateNotification(text: String, paused: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(text, paused))
    }
}
