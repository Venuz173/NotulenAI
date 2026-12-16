package com.geochem.notulenai

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.geochem.notulenai.core.ProcessProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Layanan latar depan selama proses AI berjalan. Tanpa ini Android bisa memutus
 * internet app saat layar mati atau pengguna pindah aplikasi, sehingga proses
 * rapat panjang gagal di tengah jalan. Layanan berhenti sendiri bila semua proses selesai.
 */
class ProcessingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val titles = mutableMapOf<String, String>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel(this)
        val first = buildNotification("Menyiapkan proses AI…", "", null)
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        runCatching { ServiceCompat.startForeground(this, NOTIF_ID, first, type) }
            .onFailure { stopSelf(); return START_NOT_STICKY }
        acquireLocks()
        if (watcher == null) watcher = scope.launch {
            val app = application as NotulenApp
            app.processing.states.collect { states ->
                val running = states.entries.firstOrNull { it.value is ProcessState.Running }
                if (running == null) {
                    stopNow()
                    return@collect
                }
                val st = running.value as ProcessState.Running
                val title = titles.getOrPut(running.key) { runCatching { app.repo.load(running.key)?.title }.getOrNull().orEmpty().ifBlank { "Rapat" } }
                val others = states.values.count { it is ProcessState.Running } - 1
                val name = if (others > 0) "$title (+$others lainnya)" else title
                val n = buildNotification(name, st.step, st.progress, running.key)
                getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(title: String, step: String, progress: Float?, meetingId: String? = null): android.app.Notification {
        val open = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (meetingId != null) open.putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_MEETING + meetingId)
        val pi = PendingIntent.getActivity(this, 2, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val pct = progress?.let { ProcessProgress.percent(it) }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(if (pct != null && step.isNotEmpty()) "$step $pct%" else step)
            .setProgress(100, pct ?: 0, pct == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(pi)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun acquireLocks() {
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NotulenAI:proses")
                .apply { setReferenceCounted(false); acquire(3 * 60 * 60_000L) }
        }
        if (wifiLock == null) {
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
            wifiLock = runCatching {
                (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
                    .createWifiLock(mode, "NotulenAI:proses")
                    .apply { setReferenceCounted(false); acquire() }
            }.getOrNull()
        }
    }

    private fun stopNow() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 membatasi lama layanan dataSync; hentikan dengan rapi.
        stopNow()
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "proses_ai"
        private const val NOTIF_ID = 2

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, ProcessingService::class.java)) }
        }

        fun createChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(CHANNEL_ID, "Proses AI", NotificationManager.IMPORTANCE_LOW)
                ch.description = "Progres pembuatan transkrip dan notulen"
                nm.createNotificationChannel(ch)
            }
        }
    }
}
