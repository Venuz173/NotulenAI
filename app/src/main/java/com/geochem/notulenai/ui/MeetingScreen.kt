package com.geochem.notulenai.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.ProcessState
import com.geochem.notulenai.core.Dictionary
import com.geochem.notulenai.core.DictSource
import com.geochem.notulenai.core.DocKind
import com.geochem.notulenai.core.LiveChunk
import com.geochem.notulenai.core.Meeting
import com.geochem.notulenai.core.MeetingLanguage
import com.geochem.notulenai.core.MeetingType
import com.geochem.notulenai.core.ProcessOptions
import com.geochem.notulenai.core.Prompts
import com.geochem.notulenai.core.Template
import com.geochem.notulenai.core.findTimestamps
import com.geochem.notulenai.core.formatClock
import com.geochem.notulenai.core.formatDurationShort
import com.geochem.notulenai.core.minutesBody
import com.geochem.notulenai.core.parseMinutes
import com.geochem.notulenai.core.parseTranscript
import com.geochem.notulenai.core.ProcessProgress
import com.geochem.notulenai.core.shortDate
import com.geochem.notulenai.core.stripCodeFence
import com.geochem.notulenai.export.Exporter
import com.geochem.notulenai.friendlyError
import com.geochem.notulenai.recorder.WaveformExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class MeetingData(
    val meeting: Meeting,
    val minutes: String,
    val transcript: String,
    val live: List<LiveChunk>,
    val types: List<MeetingType>,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MeetingScreen(nav: NavController, id: String) {
    val ctx = LocalContext.current
    val app = NotulenApp.instance
    val scope = rememberCoroutineScope()
    val version by app.dataVersion.collectAsState()
    val states by app.processing.states.collectAsState()
    val state = states[id]
    val partials by app.processing.partials.collectAsState()
    val partial = partials[id].orEmpty()

    var data by remember { mutableStateOf<MeetingData?>(null) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(version) {
        val d = withContext(Dispatchers.IO) {
            app.repo.load(id)?.let { m ->
                MeetingData(m, app.repo.readDoc(id, DocKind.MINUTES), app.repo.readDoc(id, DocKind.TRANSCRIPT), app.repo.readLive(id), app.repo.loadTypes())
            }
        }
        if (d == null) missing = true else data = d
    }
    if (missing) {
        LaunchedEffect(Unit) {
            Toast.makeText(ctx, "Data rapat tidak ditemukan.", Toast.LENGTH_SHORT).show()
            nav.popBackStack()
        }
        return
    }
    val d = data ?: return
    val m = d.meeting

    // Pemutar dan gelombang suara
    val player = remember(id) { PlayerController(app.repo.audioPath(m).toString(), m.durationMs) }
    DisposableEffect(id) { onDispose { player.release() } }
    LaunchedEffect(player.playing) {
        while (player.playing) {
            player.tick()
            delay(200)
        }
    }
    var levels by remember { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(id) {
        levels = withContext(Dispatchers.IO) {
            app.repo.readLevels(id)?.takeIf { it.isNotEmpty() } ?: runCatching {
                WaveformExtractor.compute(app.repo.audioPath(m).toString()).also { if (it.isNotEmpty()) app.repo.writeLevels(id, it) }
            }.getOrNull()
        }
    }

    var tab by rememberSaveable { mutableStateOf(0) }
    var details by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var processSheet by remember { mutableStateOf<Boolean?>(null) } // null = tertutup, true = hanya notulen
    var shareSheet by remember { mutableStateOf(false) }
    var askSheet by remember { mutableStateOf(false) }
    var editInfo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmRedo by remember { mutableStateOf(false) }
    var needKey by remember { mutableStateOf(false) }

    // Mode edit (notulen/transkrip) dengan simpan otomatis
    var editing by remember { mutableStateOf(false) }
    var editText by remember { mutableStateOf("") }
    var lastSaved by remember { mutableStateOf("") }
    var savedLabel by remember { mutableStateOf("") }
    var suggestion by remember { mutableStateOf<Dictionary.Correction?>(null) }
    val ignored = remember { mutableStateListOf<String>() }
    val editKind = if (tab == 2) DocKind.TRANSCRIPT else DocKind.MINUTES

    fun startEdit() {
        editText = if (editKind == DocKind.TRANSCRIPT) d.transcript else d.minutes
        lastSaved = editText
        savedLabel = ""
        editing = true
    }
    LaunchedEffect(editText, editing) {
        if (!editing || editText == lastSaved) return@LaunchedEffect
        savedLabel = "Menyimpan…"
        delay(1200)
        val before = lastSaved
        val after = editText
        withContext(Dispatchers.IO) { app.repo.writeDoc(id, editKind, after) }
        lastSaved = after
        savedLabel = "Tersimpan ✓"
        Dictionary.detectCorrection(before, after)?.let { c ->
            if (c.right !in ignored) suggestion = c
        }
    }
    fun finishEdit() {
        editing = false
        suggestion = null
        scope.launch {
            withContext(Dispatchers.IO) { if (editText != lastSaved) app.repo.writeDoc(id, editKind, editText) }
            app.notifyChanged()
        }
    }

    // Pesan setelah proses selesai/gagal
    LaunchedEffect(state) {
        if (state is ProcessState.Done) {
            Toast.makeText(ctx, state.message, Toast.LENGTH_LONG).show()
            app.processing.clear(id)
            tab = 0
        }
    }
    val view = LocalView.current
    DisposableEffect(state is ProcessState.Running) {
        view.keepScreenOn = state is ProcessState.Running
        onDispose { view.keepScreenOn = false }
    }

    val summary = remember(d.minutes) { parseMinutes(d.minutes) }
    val body = remember(d.minutes) { minutesBody(d.minutes) }
    val lines = remember(d.transcript) { parseTranscript(d.transcript) }
    val listState = rememberLazyListState()
    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 90 } }
    val types = m.types.mapNotNull { tid -> d.types.firstOrNull { it.id == tid } }
    val hasMinutes = d.minutes.isNotBlank()
    val hasTranscript = d.transcript.isNotBlank()

    fun requireKey(block: () -> Unit) {
        if (app.settings.apiKey.isEmpty()) needKey = true else block()
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = if (collapsed) barColor() else Color.Transparent),
                navigationIcon = { IconButton(onClick = { if (editing) finishEdit() else nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") } },
                title = {
                    AnimatedVisibility(collapsed) {
                        Text(m.title.ifBlank { "Rapat" }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    }
                },
                actions = {
                    if (editing) {
                        TextButton(onClick = { finishEdit() }) { Text("Selesai") }
                    } else {
                        IconButton(onClick = { requireKey { askSheet = true } }) { Icon(Icons.Rounded.AutoAwesome, "Tanya AI", tint = Brand.Blue) }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Menu") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Ubah info rapat") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; editInfo = true })
                                DropdownMenuItem(text = { Text("Tanya AI") }, leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null) }, onClick = { menu = false; requireKey { askSheet = true } })
                                if (hasTranscript) DropdownMenuItem(text = { Text("Susun ulang notulen") }, leadingIcon = { Icon(Icons.Rounded.Description, null) }, onClick = { menu = false; requireKey { processSheet = true } })
                                DropdownMenuItem(text = { Text("Proses ulang dari rekaman") }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) }, onClick = { menu = false; requireKey { if (hasMinutes || hasTranscript) confirmRedo = true else processSheet = false } })
                                DropdownMenuItem(text = { Text("Hapus rapat", color = Brand.Red) }, leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Brand.Red) }, onClick = { menu = false; confirmDelete = true })
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!editing) Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Column(Modifier.fillMaxWidth().glassSurface(RoundedCornerShape(24.dp), strong = true).padding(10.dp)) {
                    when {
                        state is ProcessState.Running -> {
                            Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(state.step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                if (state.progress != null) Text(
                                    "${ProcessProgress.percent(state.progress)}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Brand.Blue,
                                    modifier = Modifier.padding(start = 10.dp),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            if (state.progress != null) {
                                val shown by animateFloatAsState(state.progress, label = "progres")
                                LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth())
                            } else LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(
                                "Boleh pindah aplikasi atau mematikan layar. Progres juga tampil di notifikasi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Brand.Muted,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            )
                        }
                        !hasMinutes -> Button(
                            onClick = { requireKey { processSheet = false } },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) { Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("Proses dengan AI") }
                        else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val pad = PaddingValues(horizontal = 10.dp)
                            OutlinedButton(onClick = { Exporter.saveToDrive(ctx, m) }, contentPadding = pad, modifier = Modifier.weight(1f).height(52.dp)) {
                                Icon(Icons.Rounded.CloudUpload, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                Text("Simpan ke Drive", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            Button(onClick = { shareSheet = true }, contentPadding = pad, modifier = Modifier.weight(1f).height(52.dp)) {
                                Icon(Icons.Rounded.IosShare, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                Text("Bagikan & ekspor", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (editing) {
            Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (editKind == DocKind.TRANSCRIPT) "Edit transkrip" else "Edit notulen", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(savedLabel, style = MaterialTheme.typography.labelMedium, color = Brand.Green)
                }
                suggestion?.let { c ->
                    Spacer(Modifier.height(8.dp))
                    GlassCard(padding = 12) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Spellcheck, null, tint = Brand.Blue)
                            Spacer(Modifier.width(10.dp))
                            Text("Tambahkan \"${c.right}\" ke kamus ejaan? AI akan memakai ejaan ini, bukan \"${c.wrong}\".", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { ignored.add(c.right); suggestion = null }) { Text("Abaikan") }
                            TextButton(onClick = {
                                suggestion = null
                                scope.launch(Dispatchers.IO) {
                                    app.repo.saveDictionary(Dictionary.add(app.repo.loadDictionary(), c.right, DictSource.CORRECTION, c.wrong))
                                }
                                Toast.makeText(ctx, "Ditambahkan ke kamus ejaan", Toast.LENGTH_SHORT).show()
                            }) { Text("Tambahkan") }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(bottom = 12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
            return@Scaffold
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Judul besar + info ringkas
            item {
                Column {
                    Text(m.title.ifBlank { "Rapat" }, style = MaterialTheme.typography.headlineMedium, color = Brand.Navy)
                    Spacer(Modifier.height(4.dp))
                    Text("${shortDate(m.date)} · ${m.startTime} · ${formatDurationShort(m.durationMs)}", style = MaterialTheme.typography.bodyMedium, color = Brand.Muted)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (m.participantList.isNotEmpty()) AvatarRow(m.participantList)
                        Spacer(Modifier.weight(1f))
                        Row(
                            Modifier.clip(RoundedCornerShape(50)).clickable { details = !details }.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Detail", style = MaterialTheme.typography.labelLarge, color = Brand.Blue)
                            Icon(if (details) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Brand.Blue)
                        }
                    }
                    if (types.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { types.forEach { TypeTag(it, small = false) } }
                    }
                    AnimatedVisibility(details) {
                        GlassCard(Modifier.padding(top = 10.dp)) {
                            DetailRow("Tempat", m.location)
                            DetailRow("Peserta", m.participants)
                            DetailRow("Agenda", m.agenda)
                            DetailRow("Notulis", app.settings.notulis)
                            TextButton(onClick = { editInfo = true }) { Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Ubah info rapat") }
                        }
                    }
                }
            }
            item { PlayerCard(player, levels, m.marks) }
            if (m.marks.isNotEmpty()) item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (mk in m.marks) AssistChip(
                        onClick = { player.seekTo(mk.atMs, play = true) },
                        label = { Text("★ ${formatClock(mk.atMs)}  ${mk.text}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Brand.MarkYellow.copy(alpha = 0.55f)),
                        border = null,
                    )
                }
            }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    listOf("Ringkasan", "Notulen", "Transkrip").forEachIndexed { i, label ->
                        SegmentedButton(selected = tab == i, onClick = { tab = i }, shape = SegmentedButtonDefaults.itemShape(i, 3)) { Text(label) }
                    }
                }
            }

            when (tab) {
                0 -> if (!hasMinutes) item { EmptyTab(state, hasTranscript) } else {
                    if (summary.summary.isNotBlank()) item {
                        SummaryCard("Ringkasan", Brand.Blue) { Text(summary.summary, style = MaterialTheme.typography.bodyLarge) }
                    }
                    if (summary.decisions.isNotEmpty()) item {
                        SummaryCard("Keputusan", Brand.Green) { BulletList(summary.decisions) }
                    }
                    if (summary.actions.isNotEmpty()) item {
                        SummaryCard("Tindak lanjut", Brand.Amber) {
                            summary.actions.forEachIndexed { i, a ->
                                ActionRow(a, i in m.doneActions) {
                                    val done = if (i in m.doneActions) m.doneActions - i else m.doneActions + i
                                    val updated = m.copy(doneActions = done)
                                    data = d.copy(meeting = updated)
                                    scope.launch(Dispatchers.IO) { app.repo.save(updated) }
                                }
                            }
                        }
                    }
                    if (summary.openIssues.isNotEmpty()) item {
                        SummaryCard("Perlu dipastikan", Color(0xFF7E57C2)) { BulletList(summary.openIssues) }
                    }
                    if (summary.isEmpty) item {
                        GlassCard { Text("Ringkasan tidak terbaca dari notulen ini. Lihat tab Notulen.", color = Brand.Muted) }
                    }
                }
                1 -> if (!hasMinutes) item { EmptyTab(state, hasTranscript) } else {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(summary.title.ifBlank { "Notulen" }, style = MaterialTheme.typography.titleMedium, color = Brand.Navy, modifier = Modifier.weight(1f))
                            TextButton(onClick = { startEdit() }) { Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Edit") }
                        }
                    }
                    if (summary.header.isNotEmpty()) item {
                        GlassCard {
                            for ((k, v) in summary.header) DetailRow(k, v)
                        }
                    }
                    item { GlassCard { MarkdownView(body) } }
                }
                else -> if (!hasTranscript) {
                    if (partial.isNotBlank()) {
                        item { Text("Transkrip sementara (masih diproses)", style = MaterialTheme.typography.titleSmall, color = Brand.Muted) }
                        items(parseTranscript(partial)) { line -> TranscriptRow(line) { player.seekTo(it, play = true) } }
                    } else if (d.live.any { it.text.isNotBlank() }) {
                        item { Text("Teks langsung (pratinjau saat merekam)", style = MaterialTheme.typography.titleSmall, color = Brand.Muted) }
                        items(d.live.filter { it.text.isNotBlank() || it.unclear }) { c ->
                            TranscriptRow(com.geochem.notulenai.core.TranscriptLine(c.startMs, null, c.text.ifBlank { "⚠ ${c.note}" })) { player.seekTo(it, play = true) }
                        }
                    } else item { EmptyTab(state, false) }
                } else {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Ketuk label waktu untuk memutar", style = MaterialTheme.typography.bodySmall, color = Brand.Muted, modifier = Modifier.weight(1f))
                            TextButton(onClick = { startEdit() }) { Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Edit") }
                        }
                    }
                    items(lines) { line -> TranscriptRow(line) { player.seekTo(it, play = true) } }
                }
            }
        }
    }

    // ---------- Lembar & dialog ----------

    processSheet?.let { onlyMinutes ->
        ProcessSheet(
            meeting = m,
            onlyMinutes = onlyMinutes,
            onDismiss = { processSheet = null },
            onStart = { opts ->
                processSheet = null
                app.settings.defaultTemplate = opts.template
                app.settings.defaultLanguage = opts.language
                app.settings.diarize = opts.diarize
                app.settings.minutesInEnglish = opts.minutesInEnglish
                app.processing.start(id, opts, onlyMinutes)
            },
        )
    }
    if (shareSheet) ShareSheet(m, onDismiss = { shareSheet = false })
    if (askSheet) AskSheet(m, d.minutes, d.transcript, onDismiss = { askSheet = false }) { ms ->
        askSheet = false
        player.seekTo(ms, play = true)
    }
    if (editInfo) EditInfoDialog(m, d.types, onDismiss = { editInfo = false }) { updated, newTypes ->
        editInfo = false
        scope.launch {
            withContext(Dispatchers.IO) {
                if (newTypes != d.types) app.repo.saveTypes(newTypes)
                app.repo.save(updated)
                app.repo.saveDictionary(Dictionary.rememberParticipants(app.repo.loadDictionary(), updated.participantList - m.participantList.toSet()))
            }
            app.notifyChanged()
            if (hasMinutes) Toast.makeText(ctx, "Pilih \"Susun ulang notulen\" di menu ⋮ agar info baru masuk ke notulen.", Toast.LENGTH_LONG).show()
        }
    }
    if (confirmDelete) ConfirmDialog(
        title = "Hapus rapat ini?",
        message = "Rekaman, transkrip, dan notulen di HP ini akan dihapus permanen. File yang sudah disimpan ke Google Drive tidak ikut terhapus.",
        confirm = "Hapus",
        destructive = true,
        onDismiss = { confirmDelete = false },
    ) {
        confirmDelete = false
        player.release()
        scope.launch {
            withContext(Dispatchers.IO) { app.repo.delete(id) }
            app.notifyChanged()
            nav.popBackStack()
        }
    }
    if (confirmRedo) ConfirmDialog(
        title = "Proses ulang dari rekaman?",
        message = "Transkrip dan notulen yang ada akan diganti dengan hasil baru.",
        confirm = "Lanjut",
        onDismiss = { confirmRedo = false },
    ) {
        confirmRedo = false
        processSheet = false
    }
    if (needKey) ConfirmDialog(
        title = "API key belum diisi",
        message = "Isi API key Gemini (gratis) di Pengaturan terlebih dahulu.",
        confirm = "Buka Pengaturan",
        onDismiss = { needKey = false },
    ) {
        needKey = false
        nav.navigate("settings")
    }
    if (state is ProcessState.Failed) AlertDialog(
        onDismissRequest = { app.processing.clear(id) },
        title = { Text("Proses gagal") },
        text = {
            BlurBehindDialog()
            Column {
                Text(state.message)
                if (hasTranscript) {
                    Spacer(Modifier.height(10.dp))
                    Text("Transkrip sudah tersimpan, jadi \"Coba lagi\" langsung menyusun notulen.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                }
                if (state.network) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Tips: bila sering terputus saat layar mati, atur baterai Notulen AI ke \"Tidak dibatasi\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = Brand.Muted,
                    )
                    TextButton(onClick = { openBatterySettings(ctx) }, contentPadding = PaddingValues(0.dp)) { Text("Buka pengaturan baterai") }
                }
            }
        },
        dismissButton = { TextButton(onClick = { app.processing.clear(id) }) { Text("Tutup") } },
        confirmButton = {
            TextButton(onClick = {
                app.processing.clear(id)
                requireKey { app.processing.retry(id) }
            }) { Text("Coba lagi") }
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Brand.Muted, modifier = Modifier.width(110.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun EmptyTab(state: ProcessState?, hasTranscript: Boolean) {
    GlassCard(padding = 20) {
        Text(
            when {
                state is ProcessState.Running -> "Sedang diproses. Hasilnya muncul di sini."
                hasTranscript -> "Transkrip sudah ada. Pilih \"Susun ulang notulen\" di menu ⋮ untuk membuat notulen."
                else -> "Belum diproses. Tekan \"Proses dengan AI\" untuk membuat transkrip, ringkasan, dan notulen."
            },
            color = Brand.Muted,
        )
    }
}

/** Lembar "Proses dengan AI": bentuk notulen, bahasa rapat, bedakan pembicara. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ProcessSheet(meeting: Meeting, onlyMinutes: Boolean, onDismiss: () -> Unit, onStart: (ProcessOptions) -> Unit) {
    val s = NotulenApp.instance.settings
    var template by remember { mutableStateOf(s.defaultTemplate) }
    var language by remember { mutableStateOf(meeting.language) }
    var diarize by remember { mutableStateOf(s.diarize) }
    var english by remember { mutableStateOf(s.minutesInEnglish) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White.copy(alpha = 0.97f)) {
        BlurBehindDialog()
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(if (onlyMinutes) "Susun ulang notulen" else "Proses dengan AI", style = MaterialTheme.typography.titleLarge)
            Text(
                if (onlyMinutes) "Notulen dibuat ulang dari transkrip yang ada." else "Rekaman diunggah ke Gemini, lalu dibuat transkrip, ringkasan, dan notulen.",
                style = MaterialTheme.typography.bodySmall, color = Brand.Muted,
            )
            Spacer(Modifier.height(14.dp))
            SectionLabel("Bentuk notulen")
            for (t in Template.entries) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { template = t }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = template == t, onClick = { template = t })
                    Column {
                        Text(t.label, style = MaterialTheme.typography.bodyLarge)
                        Text(t.description, style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                    }
                }
            }
            if (!onlyMinutes) {
                Spacer(Modifier.height(10.dp))
                SectionLabel("Bahasa yang dipakai dalam rapat")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (l in MeetingLanguage.entries) {
                        androidx.compose.material3.FilterChip(selected = language == l, onClick = { language = l }, label = { Text(l.label) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Bedakan pembicara", style = MaterialTheme.typography.bodyLarge)
                        Text("Transkrip ditulis per pembicara (nama bila disebut).", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                    }
                    Switch(checked = diarize, onCheckedChange = { diarize = it })
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionLabel("Bahasa notulen")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !english, onClick = { english = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Indonesia") }
                SegmentedButton(selected = english, onClick = { english = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("English") }
            }
            Spacer(Modifier.height(10.dp))
            Text("Jenis rapat dan kamus ejaan ikut dikirim sebagai petunjuk, supaya nama dan istilah ditulis benar.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { onStart(ProcessOptions(template, language, diarize, english)) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text(if (onlyMinutes) "Susun notulen" else "Proses sekarang") }
        }
    }
}

/** Lembar "Bagikan & ekspor". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSheet(m: Meeting, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    fun run(block: () -> Unit) {
        onDismiss()
        runCatching(block).onFailure { Toast.makeText(ctx, "Gagal: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White.copy(alpha = 0.97f)) {
        BlurBehindDialog()
        Column(Modifier.padding(bottom = 24.dp)) {
            Text("Bagikan & ekspor", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            MenuRow(Icons.AutoMirrored.Rounded.Send, "Kirim teks notulen", "WhatsApp, email, dll.") { run { Exporter.shareText(ctx, m) } }
            MenuRow(Icons.Rounded.ContentCopy, "Salin notulen") { run { Exporter.copy(ctx, "Notulen", com.geochem.notulenai.core.markdownToChat(Exporter.minutes(m))) } }
            MenuRow(Icons.Rounded.ContentCopy, "Salin transkrip") { run { Exporter.copy(ctx, "Transkrip", Exporter.transcript(m)) } }
            MenuRow(Icons.Rounded.PictureAsPdf, "PDF", tint = Brand.Red) {
                run { Exporter.pdf(ctx, m)?.let { Exporter.share(ctx, listOf(it), "application/pdf", "Notulen: ${m.title}") } ?: Exporter.toast(ctx, "Notulen belum dibuat.") }
            }
            MenuRow(Icons.Rounded.Description, "Word (.docx)") {
                run { Exporter.docx(ctx, m)?.let { Exporter.share(ctx, listOf(it), Exporter.WORD_MIME, "Notulen: ${m.title}") } ?: Exporter.toast(ctx, "Notulen belum dibuat.") }
            }
            MenuRow(Icons.AutoMirrored.Rounded.TextSnippet, "Teks (.txt)", "Notulen + transkrip") {
                run { Exporter.txt(ctx, m)?.let { Exporter.share(ctx, listOf(it), "text/plain", "Notulen: ${m.title}") } ?: Exporter.toast(ctx, "Belum ada teks.") }
            }
            MenuRow(Icons.Rounded.AudioFile, "File rekaman") {
                run { Exporter.audioCopy(ctx, m)?.let { Exporter.share(ctx, listOf(it), m.audioMime.ifEmpty { "audio/*" }, "Rekaman: ${m.title}") } ?: Exporter.toast(ctx, "File rekaman tidak ada.") }
            }
        }
    }
}

private data class QA(val question: String, val answer: String?, val error: String? = null)

/** Tanya AI tentang isi rapat ini saja. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AskSheet(m: Meeting, minutes: String, transcript: String, onDismiss: () -> Unit, onSeek: (Long) -> Unit) {
    val app = NotulenApp.instance
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    val history = remember { mutableStateListOf<QA>() }
    fun ask(q: String) {
        val text = q.trim()
        if (text.isEmpty()) return
        question = ""
        history.add(QA(text, null))
        val idx = history.lastIndex
        scope.launch {
            try {
                val a = withContext(Dispatchers.IO) { app.gemini().generate(Prompts.askAboutMeeting(m, minutes, transcript, text)) }
                history[idx] = QA(text, stripCodeFence(a))
            } catch (e: Exception) {
                history[idx] = QA(text, null, friendlyError(e))
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White.copy(alpha = 0.97f)) {
        BlurBehindDialog()
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Brand.Blue)
                Spacer(Modifier.width(8.dp))
                Text("Tanya AI", style = MaterialTheme.typography.titleLarge)
            }
            Text("Jawaban hanya dari isi rapat ini.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (history.isEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (s in listOf("Apa saja keputusannya?", "Siapa mengerjakan apa?", "Apa yang belum jelas?", "Buat draf pesan ringkasan untuk peserta")) {
                            AssistChip(onClick = { ask(s) }, label = { Text(s) })
                        }
                    }
                }
                for (qa in history) {
                    Text(
                        qa.question,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(Brand.BlueLight).padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    )
                    when {
                        qa.error != null -> Text(qa.error, color = Brand.Red, style = MaterialTheme.typography.bodyMedium)
                        qa.answer == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                        else -> {
                            MarkdownView(com.geochem.notulenai.core.parseMarkdown(qa.answer))
                            val stamps = findTimestamps(qa.answer)
                            if (stamps.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for ((_, ms) in stamps.take(8)) AssistChip(
                                    onClick = { onSeek(ms) },
                                    label = { Text(formatClock(ms)) },
                                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp)) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = question, onValueChange = { question = it },
                    placeholder = { Text("Tanyakan sesuatu tentang rapat ini…") },
                    modifier = Modifier.weight(1f), maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                IconButton(onClick = { ask(question) }, enabled = question.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, "Kirim", tint = Brand.Blue) }
            }
        }
    }
}

/** Ubah info rapat: judul, tanggal, jam, tempat, peserta, agenda, jenis. */
@Composable
private fun EditInfoDialog(m: Meeting, allTypes: List<MeetingType>, onDismiss: () -> Unit, onSave: (Meeting, List<MeetingType>) -> Unit) {
    var title by remember { mutableStateOf(m.title) }
    var date by remember { mutableStateOf(m.date) }
    var time by remember { mutableStateOf(m.startTime) }
    var location by remember { mutableStateOf(m.location) }
    var participants by remember { mutableStateOf(m.participants) }
    var agenda by remember { mutableStateOf(m.agenda) }
    var selected by remember { mutableStateOf(m.types) }
    var types by remember { mutableStateOf(allTypes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Info rapat") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                BlurBehindDialog()
                OutlinedTextField(title, { title = it }, label = { Text("Judul rapat") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(date, { date = it }, label = { Text("Tanggal (tttt-bb-hh)") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(time, { time = it }, label = { Text("Jam") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(location, { location = it }, label = { Text("Tempat") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(participants, { participants = it }, label = { Text("Peserta (pisahkan dengan koma)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(agenda, { agenda = it }, label = { Text("Agenda") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text("Jenis rapat", style = MaterialTheme.typography.labelLarge, color = Brand.Muted)
                TypePicker(types, selected, { selected = it }) { t -> types = types + t }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    m.copy(
                        title = title.trim(), date = date.trim(), startTime = time.trim(), location = location.trim(),
                        participants = participants.trim(), agenda = agenda.trim(), types = selected,
                    ),
                    types,
                )
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
