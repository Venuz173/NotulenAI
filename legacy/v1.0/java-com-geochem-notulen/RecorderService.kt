package com.geochem.notulen

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat

/**
 * Layanan latar depan (foreground service) agar rekaman tetap berjalan
 * walau layar mati atau pengguna membuka aplikasi lain.
 * Format AAC (ADTS): tetap bisa diputar walau rekaman terhenti mendadak.
 */
class RecorderService : Service() {

    companion object {
        const val ACTION_START = "com.geochem.notulen.START"
        const val ACTION_PAUSE = "com.geochem.notulen.PAUSE"
        const val ACTION_RESUME = "com.geochem.notulen.RESUME"
        const val ACTION_STOP = "com.geochem.notulen.STOP"
        const val EXTRA_PATH = "path"
        private const val CHANNEL_ID = "rekam_rapat"
        private const val NOTIF_ID = 1001

        @Volatile var isRecording = false
            private set
        @Volatile var isPaused = false
            private set
        @Volatile var currentMeetingId: String? = null
            private set
        @Volatile var lastError: String? = null

        @Volatile private var segmentStart = 0L
        @Volatile private var accumulated = 0L

        fun elapsedMs(): Long {
            if (!isRecording || isPaused) return accumulated
            return accumulated + (SystemClock.elapsedRealtime() - segmentStart)
        }
    }

    private var recorder: MediaRecorder? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val path = intent.getStringExtra(EXTRA_PATH)
                val id = intent.getStringExtra(EXTRA_ID)
                if (path != null && id != null) startRecording(path, id) else stopSelf()
            }
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun startRecording(path: String, id: String) {
        if (isRecording) return
        lastError = null
        currentMeetingId = id
        createChannel()
        val notification = buildNotification("Sedang merekam rapat…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notification)
        }

        try {
            val r = newRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000)
            r.setAudioEncodingBitRate(32_000) // ±14 MB per jam
            r.setOutputFile(path)
            r.prepare()
            r.start()
            recorder = r
            accumulated = 0L
            segmentStart = SystemClock.elapsedRealtime()
            isPaused = false
            isRecording = true

            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NotulenAI:rekam").apply {
                setReferenceCounted(false)
                acquire(8 * 60 * 60 * 1000L)
            }
        } catch (e: Exception) {
            lastError = e.message ?: e.javaClass.simpleName
            releaseRecorder()
            isRecording = false
            currentMeetingId = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    @Suppress("DEPRECATION")
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()

    private fun pauseRecording() {
        val r = recorder ?: return
        if (!isRecording || isPaused) return
        try {
            r.pause()
            accumulated += SystemClock.elapsedRealtime() - segmentStart
            isPaused = true
            updateNotification("Rekaman dijeda")
        } catch (e: Exception) {
            lastError = e.message
        }
    }

    private fun resumeRecording() {
        val r = recorder ?: return
        if (!isRecording || !isPaused) return
        try {
            r.resume()
            segmentStart = SystemClock.elapsedRealtime()
            isPaused = false
            updateNotification("Sedang merekam rapat…")
        } catch (e: Exception) {
            lastError = e.message
        }
    }

    private fun stopRecording() {
        if (isRecording && !isPaused) {
            accumulated += SystemClock.elapsedRealtime() - segmentStart
        }
        releaseRecorder()
        isRecording = false
        isPaused = false
        currentMeetingId = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseRecorder() {
        recorder?.let {
            try {
                it.stop()
            } catch (e: Exception) {
                // stop() bisa gagal bila rekaman sangat pendek; file tetap ada.
            }
            it.release()
        }
        recorder = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        if (isRecording) {
            if (!isPaused) accumulated += SystemClock.elapsedRealtime() - segmentStart
            releaseRecorder()
            isRecording = false
            isPaused = false
            currentMeetingId = null
        }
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

    private fun buildNotification(text: String): android.app.Notification {
        val open = Intent(this, RecordActivity::class.java)
            .putExtra(EXTRA_ID, currentMeetingId)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(
            this, 0, open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Notulen AI")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(text))
    }
}
