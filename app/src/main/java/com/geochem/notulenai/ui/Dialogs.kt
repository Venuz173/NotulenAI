package com.geochem.notulenai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.geochem.notulenai.BuildConfig
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.core.AiJson
import com.geochem.notulenai.core.GeminiClient
import com.geochem.notulenai.core.InlineAudio
import com.geochem.notulenai.core.MicTestResult
import com.geochem.notulenai.core.Prompts
import com.geochem.notulenai.core.parseMarkdown
import com.geochem.notulenai.core.pcm16ToWav
import com.geochem.notulenai.friendlyError
import com.geochem.notulenai.recorder.AacRecorder
import com.geochem.notulenai.recorder.MicSampler
import com.geochem.notulenai.update.ApkInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Uji mikrofon 10 detik: rekam, kirim ke Gemini, tampilkan yang terdengar + penilaian. */
@Composable
fun MicTestDialog(onDismiss: () -> Unit) {
    val app = NotulenApp.instance
    var phase by remember { mutableStateOf("rec") } // rec, send, done, error
    var meter by remember { mutableFloatStateOf(0f) }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<MicTestResult?>(null) }
    var localDb by remember { mutableStateOf(-90.0) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        try {
            val pcm = withContext(Dispatchers.IO) {
                MicSampler.record(10) { m, p -> meter = m; progress = p }
            }
            localDb = MicSampler.describe(pcm).rmsDb
            if (app.settings.apiKey.isEmpty()) {
                error = "Rekaman uji selesai. Untuk melihat kalimat yang terdengar, isi API key Gemini di Pengaturan."
                phase = "error"
                return@LaunchedEffect
            }
            phase = "send"
            val text = withContext(Dispatchers.IO) {
                val client = app.gemini()
                val audio = InlineAudio(pcm16ToWav(pcm, AacRecorder.SAMPLE_RATE), "audio/wav")
                runCatching { client.generate(Prompts.micTest(), inline = audio, jsonOutput = true, modelOverride = GeminiClient.LIVE_MODEL, retries = 1) }
                    .getOrElse { client.generate(Prompts.micTest(), inline = audio, jsonOutput = true, retries = 1) }
            }
            result = AiJson.micTest(text)
            phase = "done"
        } catch (e: Exception) {
            error = friendlyError(e)
            phase = "error"
        }
    }

    AlertDialog(
        onDismissRequest = { if (phase != "rec") onDismiss() },
        title = { Text("Uji mikrofon") },
        text = {
            Column {
                BlurBehindDialog()
                when (phase) {
                    "rec" -> {
                        Text("Bicaralah seperti biasa dari posisi peserta rapat selama 10 detik.")
                        Spacer(Modifier.height(14.dp))
                        LevelMeter(meter)
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                    "send" -> {
                        Text("Mengirim ke Gemini untuk didengarkan…")
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    "done" -> {
                        val r = result!!
                        val (label, color) = when (r.verdict) {
                            "jelas" -> "Jelas ✓" to Brand.Green
                            "pelan" -> "Terlalu pelan" to Brand.Amber
                            "bising" -> "Bising" to Brand.Amber
                            else -> "Tidak ada suara" to Brand.Red
                        }
                        Text(label, style = MaterialTheme.typography.titleMedium, color = color)
                        Spacer(Modifier.height(8.dp))
                        Text("Yang terdengar:", style = MaterialTheme.typography.labelLarge, color = Brand.Muted)
                        Text(
                            r.heard.ifBlank { "(tidak ada ucapan yang terdengar)" },
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.BlueLight.copy(alpha = 0.5f)).padding(10.dp),
                        )
                        if (r.advice.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(r.advice, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            String.format(Locale.US, "Level rata-rata %.0f dBFS (ucapan jelas biasanya −35 s.d. −15).", localDb),
                            style = MaterialTheme.typography.bodySmall, color = Brand.Muted,
                        )
                    }
                    else -> Text(error)
                }
            }
        },
        confirmButton = { if (phase != "rec") TextButton(onClick = onDismiss) { Text("Selesai") } },
    )
}

/** Cek pembaruan dari GitHub Releases, tampilkan catatan rilis, unduh & pasang. */
@Composable
fun UpdateDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val app = NotulenApp.instance
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf(app.updates.available.value) }
    var checking by remember { mutableStateOf(release == null) }
    var error by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf<ApkInstaller.Progress?>(null) }

    LaunchedEffect(Unit) {
        if (release != null) return@LaunchedEffect
        try {
            release = app.updates.check()
        } catch (e: Exception) {
            error = friendlyError(e)
        }
        checking = false
    }
    val r = release
    val newer = r != null && app.updates.isNewer(r)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (newer) "Versi ${r!!.tag.removePrefix("v")} tersedia" else "Cek pembaruan") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                BlurBehindDialog()
                when {
                    checking -> {
                        Text("Memeriksa GitHub…")
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    error.isNotEmpty() -> Text(error)
                    r == null -> Text("Tidak ada informasi rilis.")
                    !newer -> Text("Anda sudah memakai versi terbaru (${app.updates.currentVersion}).")
                    else -> {
                        Text(
                            "Versi terpasang ${app.updates.currentVersion}" +
                                if (r.apkSize > 0) String.format(Locale.US, " · unduhan %.1f MB", r.apkSize / 1_048_576.0) else "",
                            style = MaterialTheme.typography.bodySmall, color = Brand.Muted,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (r.notes.isNotBlank()) MarkdownView(parseMarkdown(r.notes))
                        when (val p = progress) {
                            is ApkInstaller.Progress.Downloading -> {
                                Spacer(Modifier.height(10.dp))
                                Text("Mengunduh…", fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                if (p.fraction != null) LinearProgressIndicator(progress = { p.fraction }, modifier = Modifier.fillMaxWidth())
                                else LinearProgressIndicator(Modifier.fillMaxWidth())
                            }
                            ApkInstaller.Progress.NeedPermission -> {
                                Spacer(Modifier.height(10.dp))
                                Text("Izinkan \"Instal aplikasi tidak dikenal\" untuk Notulen AI, lalu kembali dan tekan Pasang lagi.", color = Brand.Amber)
                            }
                            ApkInstaller.Progress.Installing -> {
                                Spacer(Modifier.height(10.dp))
                                Text("Membuka pemasang Android…")
                            }
                            is ApkInstaller.Progress.Failed -> {
                                Spacer(Modifier.height(10.dp))
                                Text(p.message, color = Brand.Red)
                            }
                            null -> {}
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (newer && BuildConfig.SELF_UPDATE && ApkInstaller.ENABLED) {
                val busy = progress is ApkInstaller.Progress.Downloading
                TextButton(enabled = !busy, onClick = {
                    scope.launch {
                        ApkInstaller.downloadAndInstall(ctx, r!!) { progress = it }
                    }
                }) { Text(if (progress == ApkInstaller.Progress.NeedPermission) "Pasang" else "Unduh & pasang") }
            } else {
                TextButton(onClick = onDismiss) { Text("Tutup") }
            }
        },
        dismissButton = { if (newer) TextButton(onClick = onDismiss) { Text("Nanti") } },
    )
}

/** Teks panjang dalam dialog (Privasi, Lisensi, Catatan rilis). */
@Composable
fun InfoDialog(title: String, markdown: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                BlurBehindDialog()
                MarkdownView(parseMarkdown(markdown))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}

