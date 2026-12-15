package com.geochem.notulenai.ui

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.geochem.notulenai.BuildConfig
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.R
import com.geochem.notulenai.core.UpdateChecker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = NotulenApp.instance
    var dialog by remember { mutableStateOf<String?>(null) }
    var showUpdate by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") } },
                title = { Text("Tentang aplikasi") },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.logo_notulenai), contentDescription = null, modifier = Modifier.size(88.dp))
                Spacer(Modifier.height(12.dp))
                Text("Notulen AI", style = MaterialTheme.typography.headlineMedium, color = Brand.Navy)
                Text(
                    "Rekam rapat, AI menuliskan notulennya.",
                    style = MaterialTheme.typography.bodyMedium, color = Brand.Muted, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Versi ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    style = Tabular.merge(MaterialTheme.typography.labelLarge), color = Brand.Muted,
                )
            }

            GlassCard(padding = 0) {
                if (BuildConfig.SELF_UPDATE) {
                    MenuRow(Icons.Rounded.SystemUpdate, "Cek pembaruan", "Versi terpasang ${app.updates.currentVersion}") { showUpdate = true }
                    HorizontalDivider(color = Brand.Line)
                }
                MenuRow(Icons.Rounded.NewReleases, "Catatan rilis") { openUrl(ctx, UpdateChecker.RELEASES_URL) }
                HorizontalDivider(color = Brand.Line)
                MenuRow(Icons.Rounded.Code, "Kode sumber", "github.com/${UpdateChecker.OWNER}/${UpdateChecker.REPO}") { openUrl(ctx, UpdateChecker.REPO_URL) }
                HorizontalDivider(color = Brand.Line)
                MenuRow(Icons.Rounded.BugReport, "Laporkan masalah", "Lewat GitHub Issues") { openUrl(ctx, UpdateChecker.ISSUES_URL) }
            }

            GlassCard(padding = 0) {
                MenuRow(Icons.Rounded.Shield, "Privasi data") { dialog = "privacy" }
                HorizontalDivider(color = Brand.Line)
                MenuRow(Icons.Rounded.Gavel, "Lisensi open source") { dialog = "licenses" }
            }

            GlassCard {
                InfoLine("Model AI", "Google Gemini (${app.settings.model})")
                InfoLine("Android minimum", "8.0 (Oreo)")
                InfoLine("Android HP ini", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                InfoLine("Distribusi", if (BuildConfig.SELF_UPDATE) "GitHub" else "Google Play")
            }

            Text(
                "© 2026 Geochem Survey",
                style = MaterialTheme.typography.bodySmall, color = Brand.Muted,
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), textAlign = TextAlign.Center,
            )
        }
    }

    when (dialog) {
        "privacy" -> InfoDialog("Privasi data", PRIVACY) { dialog = null }
        "licenses" -> InfoDialog("Lisensi open source", LICENSES) { dialog = null }
    }
    if (showUpdate) UpdateDialog(onDismiss = { showUpdate = false })
}

@Composable
private fun InfoLine(label: String, value: String) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Brand.Muted, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1.3f))
    }
}

private val PRIVACY = """
**Rekaman dan notulen disimpan di HP Anda.** Notulen AI tidak punya server sendiri dan tidak mengumpulkan data pemakaian.

**Yang dikirim ke Google Gemini**, hanya saat Anda memakainya:
- File rekaman, saat Anda menekan Proses dengan AI. File dihapus dari server Gemini setelah transkrip selesai.
- Potongan suara ±30 detik, bila Teks langsung aktif saat merekam, dan rekaman 10 detik saat Uji mikrofon.
- Info rapat, kamus ejaan, dan nama jenis rapat sebagai petunjuk ejaan.
- Pertanyaan Tanya AI beserta isi notulen dan transkrip rapat tersebut.

Pengiriman memakai API key milik Anda sendiri dan tunduk pada ketentuan Google untuk Gemini API. Di paket gratis, Google dapat memakai data untuk meningkatkan layanannya; hindari merekam hal yang sangat rahasia, atau pakai paket berbayar.

**Kontak:** hanya kontak yang Anda pilih yang dibaca namanya. Aplikasi tidak membaca daftar kontak Anda.

**Pembaruan:** versi GitHub memeriksa GitHub Releases paling sering sekali sehari. Bisa dimatikan di Pengaturan.

**Menghapus data:** hapus rapat dari layar rapat, atau hapus data aplikasi lewat pengaturan Android.
""".trimIndent()

private val LICENSES = """
### Notulen AI
© 2026 Geochem Survey.

### Font Inter
Rasmus Andersson. SIL Open Font License 1.1.

### AndroidX, Jetpack Compose, Material Components
The Android Open Source Project. Apache License 2.0.

### Kotlin, kotlinx.coroutines, kotlinx.serialization, kotlinx-datetime, Ktor
JetBrains s.r.o. Apache License 2.0.

### OkHttp, Okio
Square, Inc. Apache License 2.0.

### Ikon Material Symbols
Google. Apache License 2.0.
""".trimIndent()

