package com.geochem.notulenai.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.core.Dictionary
import com.geochem.notulenai.core.DictSource
import com.geochem.notulenai.core.Mark
import com.geochem.notulenai.core.Meeting
import com.geochem.notulenai.core.MeetingType
import com.geochem.notulenai.core.SoundWarning
import com.geochem.notulenai.core.formatClock
import com.geochem.notulenai.core.formatDuration
import com.geochem.notulenai.core.nowStamp
import com.geochem.notulenai.recorder.RecorderService
import com.geochem.notulenai.recorder.RecorderState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = NotulenApp.instance
    val scope = rememberCoroutineScope()
    val rec by RecorderState.state.collectAsState()

    var title by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var participants by rememberSaveable { mutableStateOf("") }
    var agenda by rememberSaveable { mutableStateOf("") }
    var selectedTypes by rememberSaveable { mutableStateOf(listOf<String>()) }
    var marks by remember { mutableStateOf(listOf<Mark>()) }
    var markText by rememberSaveable { mutableStateOf("") }
    var types by remember { mutableStateOf(listOf<MeetingType>()) }
    var frequent by remember { mutableStateOf(listOf<String>()) }
    var loaded by remember { mutableStateOf(false) }
    var liveOn by rememberSaveable { mutableStateOf(app.settings.liveText) }
    var confirmStop by remember { mutableStateOf(false) }
    var micTest by remember { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }

    // Muat data rapat yang sedang direkam (mis. dibuka lagi dari notifikasi)
    LaunchedEffect(Unit) {
        val (t, dict) = withContext(Dispatchers.IO) { app.repo.loadTypes() to app.repo.loadDictionary() }
        types = t
        frequent = Dictionary.frequentParticipants(dict, Meeting.splitNames(participants))
        val runningId = RecorderState.state.value.meetingId
        if (RecorderState.state.value.recording && runningId != null) {
            withContext(Dispatchers.IO) { app.repo.load(runningId) }?.let { m ->
                title = m.title; location = m.location; participants = m.participants; agenda = m.agenda
                selectedTypes = m.types; marks = m.marks
            }
            liveOn = RecorderState.state.value.liveEnabled
        }
        loaded = true
    }

    // Setelah rekaman disimpan, buka layar Hasil
    LaunchedEffect(rec.finishedId) {
        val id = rec.finishedId ?: return@LaunchedEffect
        if (stopping) {
            RecorderState.state.value = rec.copy(finishedId = null)
            nav.navigate("meeting/$id") { popUpTo("home") }
        }
    }

    /** Simpan isian ke rapat yang sedang direkam (otomatis, sedikit tertunda). */
    fun persist() {
        val id = RecorderState.state.value.meetingId ?: return
        scope.launch(Dispatchers.IO) {
            app.repo.load(id)?.let { m ->
                app.repo.save(m.copy(title = title.trim().ifEmpty { m.title }, location = location.trim(), participants = participants.trim(), agenda = agenda.trim(), types = selectedTypes, marks = marks))
            }
        }
    }
    LaunchedEffect(title, location, participants, agenda, selectedTypes) {
        if (!loaded) return@LaunchedEffect
        delay(800)
        persist()
    }

    fun startRecording() {
        if (RecorderState.state.value.recording) return
        val now = nowStamp()
        val m = Meeting(
            id = now.id, date = now.date, startTime = now.time,
            title = title.trim().ifEmpty { "Rapat ${now.date.substring(8, 10)}-${now.date.substring(5, 7)}-${now.year} ${now.time.replace(':', '.')}" },
            location = location.trim(), participants = participants.trim(), agenda = agenda.trim(),
            types = selectedTypes, audioFile = "rekaman.aac", audioMime = "audio/aac",
            language = app.settings.defaultLanguage,
        )
        title = m.title
        scope.launch {
            withContext(Dispatchers.IO) {
                app.repo.save(m)
                app.repo.saveDictionary(Dictionary.rememberParticipants(app.repo.loadDictionary(), m.participantList))
            }
            app.notifyChanged()
            RecorderService.send(ctx, RecorderService.ACTION_START) {
                putExtra(RecorderService.EXTRA_ID, m.id)
                putExtra(RecorderService.EXTRA_LIVE, liveOn)
                putExtra(RecorderService.EXTRA_LANGUAGE, m.language.name)
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true || hasMic(ctx)) startRecording()
        else Toast.makeText(ctx, "Izin mikrofon diperlukan untuk merekam.", Toast.LENGTH_LONG).show()
    }
    fun requestAndStart() {
        val needed = buildList {
            if (!hasMic(ctx)) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isEmpty()) startRecording() else permLauncher.launch(needed.toTypedArray())
    }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) micTest = true else Toast.makeText(ctx, "Izin mikrofon diperlukan.", Toast.LENGTH_LONG).show()
    }

    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        val name = uri?.let { contactName(ctx, it) } ?: return@rememberLauncherForActivityResult
        participants = appendName(participants, name)
        scope.launch(Dispatchers.IO) {
            app.repo.saveDictionary(Dictionary.add(app.repo.loadDictionary(), name, DictSource.CONTACT))
        }
    }

    fun addMark(text: String) {
        if (!rec.recording) return
        val t = text.trim().ifEmpty { "Momen penting" }
        marks = marks + Mark(rec.elapsedMs, t)
        markText = ""
        persist()
        Toast.makeText(ctx, "Tercatat pada ${formatClock(rec.elapsedMs)}", Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") } },
                title = { Text("Rekam rapat") },
            )
        },
        bottomBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .glassSurface(RoundedCornerShape(24.dp), strong = true)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!rec.recording) {
                    OutlinedButton(
                        onClick = { if (hasMic(ctx)) micTest = true else micPerm.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.height(52.dp),
                    ) { Icon(Icons.Rounded.GraphicEq, null); Spacer(Modifier.width(6.dp)); Text("Uji mik") }
                    Button(
                        onClick = { requestAndStart() },
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.Red),
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Icon(Icons.Rounded.Mic, null); Spacer(Modifier.width(8.dp)); Text("Mulai rekam", fontSize = 16.sp) }
                } else {
                    OutlinedButton(
                        onClick = { RecorderService.send(ctx, if (rec.paused) RecorderService.ACTION_RESUME else RecorderService.ACTION_PAUSE) },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Icon(if (rec.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (rec.paused) "Lanjutkan" else "Jeda")
                    }
                    Button(
                        onClick = { confirmStop = true },
                        enabled = !stopping,
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.Navy),
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Icon(Icons.Rounded.Stop, null); Spacer(Modifier.width(6.dp)); Text("Akhiri") }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Timer + meter suara
            GlassCard(padding = 20) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(10.dp).clip(CircleShape)
                            .background(if (rec.recording && !rec.paused) Brand.Red else Brand.Outline)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            stopping -> "Menyimpan rekaman…"
                            rec.recording && rec.paused -> "Rekaman dijeda"
                            rec.recording -> "Sedang merekam · tetap jalan walau layar mati"
                            rec.error != null -> rec.error!!
                            else -> "Siap merekam"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (rec.error != null && !rec.recording) Brand.Red else Brand.Muted,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    formatDuration(if (rec.recording) rec.elapsedMs else 0),
                    style = Tabular.merge(MaterialTheme.typography.displayMedium).copy(fontWeight = FontWeight.SemiBold),
                    color = if (rec.recording && !rec.paused) Brand.Red else Brand.Navy,
                )
                Spacer(Modifier.height(10.dp))
                LevelMeter(if (rec.recording && !rec.paused) rec.meter else 0f)
                AnimatedVisibility(rec.recording && rec.warning != SoundWarning.NONE) {
                    Row(
                        Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(Brand.AmberBg).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Warning, null, tint = Brand.Amber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(rec.warning.message, style = MaterialTheme.typography.bodySmall, color = Color(0xFF6B4A00))
                    }
                }
            }

            // Teks langsung
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Teks langsung", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Muncul ±30–60 detik setelah diucapkan, untuk memastikan suara terekam jelas. Transkrip akhir tetap dibuat dari rekaman utuh.",
                            style = MaterialTheme.typography.bodySmall, color = Brand.Muted,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = if (rec.recording) rec.liveEnabled else liveOn, onCheckedChange = { on ->
                        liveOn = on
                        if (rec.recording) RecorderService.send(ctx, RecorderService.ACTION_LIVE) { putExtra(RecorderService.EXTRA_LIVE, on) }
                    })
                }
                if (rec.liveStatus.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(rec.liveStatus, style = MaterialTheme.typography.bodySmall, color = Brand.Amber)
                }
                if (rec.recording && rec.liveEnabled && rec.live.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (rec.liveSending) "Mengirim potongan pertama…" else "Potongan pertama dikirim setelah 30 detik.",
                        style = MaterialTheme.typography.bodySmall, color = Brand.Muted,
                    )
                }
                for (c in rec.live.takeLast(8)) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(if (c.unclear) Brand.AmberBg else Color.Transparent)
                            .padding(if (c.unclear) 8.dp else 0.dp),
                    ) {
                        Text(formatClock(c.startMs), style = Tabular.merge(MaterialTheme.typography.labelMedium), color = Brand.Blue, modifier = Modifier.width(52.dp))
                        Column(Modifier.weight(1f)) {
                            if (c.text.isNotBlank()) Text(c.text, style = MaterialTheme.typography.bodyMedium)
                            if (c.unclear) Text("⚠ ${c.note.ifBlank { "Kurang jelas" }}", style = MaterialTheme.typography.labelMedium, color = Brand.Amber)
                        }
                    }
                }
            }

            // Catatan notulis
            if (rec.recording) GlassCard {
                Text("Catatan notulis", style = MaterialTheme.typography.titleMedium)
                Text("Tandai momen penting; AI memastikan semuanya masuk notulen.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (q in listOf("Keputusan", "Tindak lanjut", "PIC", "Tenggat", "Penting")) {
                        AssistChip(onClick = { addMark(if (markText.isBlank()) q else "$q: ${markText.trim()}") }, label = { Text(q) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = markText, onValueChange = { markText = it },
                        placeholder = { Text("Tulis catatan (opsional)") },
                        singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { addMark(markText) }) { Icon(Icons.Rounded.Star, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Catat") }
                }
                for (mk in marks.takeLast(6).reversed()) {
                    Spacer(Modifier.height(6.dp))
                    Row {
                        Text(formatClock(mk.atMs), style = Tabular.merge(MaterialTheme.typography.labelMedium), color = Brand.Amber, modifier = Modifier.width(52.dp))
                        Text(mk.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Info rapat
            GlassCard {
                Text("Info rapat", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(title, { title = it }, label = { Text("Judul rapat") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(location, { location = it }, label = { Text("Tempat") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    participants, { participants = it }, label = { Text("Peserta (pisahkan dengan koma)") }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    trailingIcon = { IconButton(onClick = { contactPicker.launch(null) }) { Icon(Icons.Rounded.Contacts, "Pilih dari kontak") } },
                )
                val suggestions = frequent.filter { s -> Meeting.splitNames(participants).none { it.equals(s, true) } }
                if (suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Sering ikut", style = MaterialTheme.typography.labelMedium, color = Brand.Muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (s in suggestions) AssistChip(onClick = { participants = appendName(participants, s) }, label = { Text("+ $s") })
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(agenda, { agenda = it }, label = { Text("Agenda") }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Spacer(Modifier.height(12.dp))
                Text("Jenis rapat", style = MaterialTheme.typography.labelLarge, color = Brand.Muted)
                Spacer(Modifier.height(4.dp))
                TypePicker(types, selectedTypes, { selectedTypes = it }) { t ->
                    types = types + t
                    scope.launch(Dispatchers.IO) { app.repo.saveTypes(types) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmStop) {
        ConfirmDialog(
            title = "Akhiri rekaman?",
            message = "Rekaman disimpan, lalu Anda bisa memprosesnya menjadi notulen.",
            confirm = "Akhiri & simpan",
            onDismiss = { confirmStop = false },
            onConfirm = {
                confirmStop = false
                stopping = true
                persist()
                RecorderService.send(ctx, RecorderService.ACTION_STOP)
            },
        )
    }
    if (micTest) MicTestDialog(onDismiss = { micTest = false })
}

/** Meter suara bersegmen: hijau → kuning → merah. */
@Composable
fun LevelMeter(level: Float) {
    val segments = 28
    Row(Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until segments) {
            val on = level * segments > i
            val color = when {
                i >= segments * 0.9 -> Brand.Red
                i >= segments * 0.7 -> Color(0xFFE0A800)
                else -> Color(0xFF2EAD6B)
            }
            Box(
                Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(3.dp))
                    .background(if (on) color else Brand.Outline.copy(alpha = 0.22f))
            )
        }
    }
}

private fun hasMic(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun appendName(current: String, name: String): String {
    val names = Meeting.splitNames(current)
    if (names.any { it.equals(name, true) }) return current
    return (names + name).joinToString(", ")
}

/** Hanya kontak yang dipilih pengguna yang dibaca (tanpa izin membaca semua kontak). */
private fun contactName(ctx: Context, uri: Uri): String? =
    ctx.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
