package com.geochem.notulenai.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.geochem.notulenai.BuildConfig
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.core.GeminiClient
import com.geochem.notulenai.friendlyError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = NotulenApp.instance
    val s = app.settings
    val scope = rememberCoroutineScope()
    val glass by s.glass.collectAsState()

    var apiKey by remember { mutableStateOf(s.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf(s.model) }
    var organization by remember { mutableStateOf(s.organization) }
    var notulis by remember { mutableStateOf(s.notulis) }
    var english by remember { mutableStateOf(s.minutesInEnglish) }
    var live by remember { mutableStateOf(s.liveText) }
    var autoUpdate by remember { mutableStateOf(s.autoUpdate) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var models by remember { mutableStateOf<List<String>?>(null) }
    var showUpdate by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }

    // Simpan saat keluar dari layar
    DisposableEffect(Unit) {
        onDispose {
            s.apiKey = apiKey
            s.model = model
            s.organization = organization
            s.notulis = notulis
            app.notifyChanged()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") } },
                title = { Text("Pengaturan") },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel("AI (Google Gemini)")
            GlassCard {
                OutlinedTextField(
                    value = apiKey, onValueChange = { apiKey = it.trim(); testResult = null },
                    label = { Text("API key Gemini") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showKey) "Sembunyikan" else "Tampilkan")
                        }
                    },
                )
                Text(
                    "Gratis dari Google AI Studio. Kunci hanya disimpan di HP ini dan dikirim langsung ke Google.",
                    style = MaterialTheme.typography.bodySmall, color = Brand.Muted,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { openUrl(ctx, "https://aistudio.google.com/apikey") }) {
                        Text("Dapatkan API key"); Spacer(Modifier.width(4.dp)); Icon(Icons.AutoMirrored.Rounded.OpenInNew, null)
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(enabled = apiKey.isNotBlank() && !testing, onClick = {
                        testing = true
                        testResult = null
                        scope.launch {
                            testResult = try {
                                val list = withContext(Dispatchers.IO) {
                                    GeminiClient(app.http, apiKey, model).listModels()
                                }
                                models = list
                                "✓ API key berfungsi (${list.size} model tersedia)."
                            } catch (e: Exception) {
                                friendlyError(e)
                            }
                            testing = false
                        }
                    }) { Text(if (testing) "Menguji…" else "Uji") }
                }
                testResult?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("✓")) Brand.Green else Brand.Red)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = model, onValueChange = { model = it.trim() },
                    label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Bawaan: ${GeminiClient.DEFAULT_MODEL} (selalu versi Flash terbaru).") },
                )
                if (models != null) TextButton(onClick = { showModelPicker = true }) { Text("Pilih dari daftar model") }
            }

            SectionLabel("Notulen")
            GlassCard {
                OutlinedTextField(
                    value = organization, onValueChange = { organization = it },
                    label = { Text("Nama organisasi (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Muncul di kepala notulen bila diisi, mis. nama kantor, RT, atau komunitas.") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                OutlinedTextField(
                    value = notulis, onValueChange = { notulis = it },
                    label = { Text("Nama notulis (opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Spacer(Modifier.height(10.dp))
                Text("Bahasa notulen bawaan", style = MaterialTheme.typography.labelLarge, color = Brand.Muted)
                Spacer(Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(selected = !english, onClick = { english = false; s.minutesInEnglish = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Indonesia") }
                    SegmentedButton(selected = english, onClick = { english = true; s.minutesInEnglish = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("English") }
                }
            }

            SectionLabel("Rekam")
            GlassCard {
                ToggleRow("Teks langsung saat merekam", "Potongan ±30 detik dikirim ke Gemini untuk pratinjau. Perlu internet; rekaman tetap aman tanpa internet.", live) {
                    live = it; s.liveText = it
                }
            }

            SectionLabel("Proses di latar belakang")
            var unrestricted by remember { mutableStateOf(isBatteryUnrestricted(ctx)) }
            androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                unrestricted = isBatteryUnrestricted(ctx)
                onPauseOrDispose { }
            }
            GlassCard(onClick = { openBatterySettings(ctx) }) {
                Text("Baterai Notulen AI", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (unrestricted) "Tidak dibatasi ✓ Proses AI tetap jalan saat layar mati."
                    else "Masih dibatasi penghemat baterai. Rapat panjang bisa terputus saat layar mati. Ketuk lalu pilih Baterai → \"Tidak dibatasi\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unrestricted) Brand.Muted else Brand.Amber,
                )
            }

            SectionLabel("Tampilan")
            GlassCard {
                Row(Modifier.fillMaxWidth().clickable { s.setGlass(true) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = glass, onClick = { s.setGlass(true) })
                    Column { Text("Glass"); Text("Permukaan tembus pandang di atas latar gradasi biru.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted) }
                }
                Row(Modifier.fillMaxWidth().clickable { s.setGlass(false) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !glass, onClick = { s.setGlass(false) })
                    Column { Text("Polos"); Text("Latar terang tanpa efek, lebih hemat baterai di HP lama.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted) }
                }
            }

            if (BuildConfig.SELF_UPDATE) {
                SectionLabel("Pembaruan")
                GlassCard {
                    ToggleRow("Cek pembaruan otomatis", "Paling sering sekali sehari, dari GitHub Releases.", autoUpdate) {
                        autoUpdate = it; s.autoUpdate = it
                    }
                    TextButton(onClick = { showUpdate = true }) { Text("Cek sekarang") }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showModelPicker) {
        val list = models.orEmpty().filter { it.contains("gemini") }
        AlertDialog(
            onDismissRequest = { showModelPicker = false },
            title = { Text("Pilih model") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BlurBehindDialog()
                    for (m in list) Row(
                        Modifier.fillMaxWidth().clickable { model = m; showModelPicker = false }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = model == m, onClick = { model = m; showModelPicker = false })
                        Text(m)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showModelPicker = false }) { Text("Tutup") } },
        )
    }
    if (showUpdate) UpdateDialog(onDismiss = { showUpdate = false })
}

@Composable
fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
