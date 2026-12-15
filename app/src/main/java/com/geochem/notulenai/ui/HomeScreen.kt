package com.geochem.notulenai.ui

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.geochem.notulenai.BuildConfig
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.ProcessState
import com.geochem.notulenai.core.DocKind
import com.geochem.notulenai.core.Meeting
import com.geochem.notulenai.core.MeetingType
import com.geochem.notulenai.core.extensionForMime
import com.geochem.notulenai.core.formatDurationShort
import com.geochem.notulenai.core.normalizeAudioMime
import com.geochem.notulenai.core.nowStamp
import com.geochem.notulenai.core.shortDate
import com.geochem.notulenai.recorder.RecorderState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val NO_TYPE = "_none"

private data class HomeData(
    val meetings: List<Meeting> = emptyList(),
    val types: List<MeetingType> = emptyList(),
    val minutes: Set<String> = emptySet(),
    val transcripts: Set<String> = emptySet(),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = NotulenApp.instance
    val scope = rememberCoroutineScope()
    val version by app.dataVersion.collectAsState()
    val rec by RecorderState.state.collectAsState()
    val processing by app.processing.states.collectAsState()
    val update by app.updates.available.collectAsState()

    var data by remember { mutableStateOf(HomeData()) }
    LaunchedEffect(version, rec.recording) {
        data = withContext(Dispatchers.IO) {
            val ms = app.repo.list()
            HomeData(
                meetings = ms,
                types = app.repo.loadTypes(),
                minutes = ms.filter { app.repo.hasDoc(it.id, DocKind.MINUTES) }.map { it.id }.toSet(),
                transcripts = ms.filter { app.repo.hasDoc(it.id, DocKind.TRANSCRIPT) }.map { it.id }.toSet(),
            )
        }
    }

    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var byType by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var showUpdate by remember { mutableStateOf(false) }
    var hasKey by remember { mutableStateOf(app.settings.apiKey.isNotEmpty()) }
    LaunchedEffect(version) { hasKey = app.settings.apiKey.isNotEmpty() }

    BackHandler(searching) {
        searching = false
        query = ""
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            Toast.makeText(ctx, "Mengimpor audio…", Toast.LENGTH_SHORT).show()
            scope.launch {
                try {
                    val id = withContext(Dispatchers.IO) { importAudio(ctx, uri) }
                    app.notifyChanged()
                    nav.navigate("meeting/$id")
                } catch (e: Exception) {
                    Toast.makeText(ctx, "Gagal mengimpor: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Saring berdasarkan jenis + kata kunci
    val q = query.trim().lowercase()
    val visible = data.meetings.filter { m ->
        val typeOk = when (filter) {
            null -> true
            NO_TYPE -> m.types.none { id -> data.types.any { it.id == id } }
            else -> filter in m.types
        }
        val textOk = q.isEmpty() || m.title.lowercase().contains(q) || m.participants.lowercase().contains(q) ||
            m.location.lowercase().contains(q) || m.agenda.lowercase().contains(q)
        typeOk && textOk
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (searching) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = barColor()),
                    title = {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Cari judul, peserta, tempat…") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Hapus") } }) else null,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    },
                    actions = { TextButton(onClick = { searching = false; query = "" }) { Text("Batal") } },
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("Notulen AI", style = MaterialTheme.typography.headlineMedium, color = Brand.Navy) },
                    actions = {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Menu") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Cari rapat") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, onClick = { menu = false; searching = true })
                                DropdownMenuItem(text = { Text("Impor rekaman") }, leadingIcon = { Icon(Icons.Rounded.FileUpload, null) }, onClick = { menu = false; importer.launch(arrayOf("audio/*")) })
                                DropdownMenuItem(text = { Text("Jenis rapat") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, null) }, onClick = { menu = false; nav.navigate("types") })
                                DropdownMenuItem(text = { Text("Kamus ejaan") }, leadingIcon = { Icon(Icons.Rounded.Spellcheck, null) }, onClick = { menu = false; nav.navigate("dictionary") })
                                DropdownMenuItem(text = { Text("Pengaturan") }, leadingIcon = { Icon(Icons.Rounded.Settings, null) }, onClick = { menu = false; nav.navigate("settings") })
                                if (BuildConfig.SELF_UPDATE) {
                                    DropdownMenuItem(text = { Text("Cek pembaruan") }, leadingIcon = { Icon(Icons.Rounded.SystemUpdate, null) }, onClick = { menu = false; showUpdate = true })
                                }
                                DropdownMenuItem(text = { Text("Tentang aplikasi") }, leadingIcon = { Icon(Icons.Rounded.Info, null) }, onClick = { menu = false; nav.navigate("about") })
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!searching) ExtendedFloatingActionButton(
                onClick = { nav.navigate("record") },
                containerColor = Brand.Red,
                contentColor = Color.White,
                icon = { Icon(Icons.Rounded.Mic, null) },
                text = { Text(if (rec.recording) "Kembali ke rekaman" else "Rekam rapat") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (rec.recording) item {
                GlassCard(onClick = { nav.navigate("record") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Brand.Red))
                        Spacer(Modifier.width(10.dp))
                        Text(if (rec.paused) "Rekaman dijeda" else "Sedang merekam", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(com.geochem.notulenai.core.formatDuration(rec.elapsedMs), style = Tabular.merge(MaterialTheme.typography.titleMedium), color = Brand.Red)
                    }
                }
            }
            update?.let { u ->
                item {
                    GlassCard(onClick = { showUpdate = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NewReleases, null, tint = Brand.Blue)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Versi ${u.tag.removePrefix("v")} tersedia", fontWeight = FontWeight.SemiBold)
                                Text("Ketuk untuk melihat catatan rilis dan memasang.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                            }
                        }
                    }
                }
            }
            if (!hasKey) item {
                GlassCard(onClick = { nav.navigate("settings") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, null, tint = Brand.Amber)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("API key Gemini belum diisi", fontWeight = FontWeight.SemiBold)
                            Text("Merekam tetap bisa. Untuk membuat notulen, isi API key gratis di Pengaturan.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                        }
                    }
                }
            }

            if (data.meetings.isNotEmpty() && !searching) {
                item {
                    TypeFilterRow(data, filter) { filter = it }
                }
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(selected = !byType, onClick = { byType = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Terbaru") }
                        SegmentedButton(selected = byType, onClick = { byType = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Per jenis") }
                    }
                }
            }

            if (data.meetings.isEmpty()) {
                item { EmptyState(onRecord = { nav.navigate("record") }, onImport = { importer.launch(arrayOf("audio/*")) }) }
            } else if (visible.isEmpty()) {
                item {
                    Text(
                        if (q.isNotEmpty()) "Tidak ada rapat yang cocok dengan \"$query\"." else "Belum ada rapat dengan jenis ini.",
                        color = Brand.Muted, modifier = Modifier.padding(16.dp),
                    )
                }
            } else if (byType && !searching) {
                // Rapat dengan beberapa jenis muncul di setiap kelompoknya
                val groups = data.types.map { t -> t to visible.filter { t.id in it.types } }.filter { it.second.isNotEmpty() }
                val untyped = visible.filter { m -> m.types.none { id -> data.types.any { it.id == id } } }
                for ((t, list) in groups) {
                    item(key = "h_${t.id}") { GroupHeader(t.name, list.size, typeColor(t.color)) }
                    items(list, key = { "${t.id}_${it.id}" }) { m -> MeetingCard(m, data, processing[m.id], rec.recording && rec.meetingId == m.id) { open(nav, m, rec.recording && rec.meetingId == m.id) } }
                }
                if (untyped.isNotEmpty()) {
                    item(key = "h_none") { GroupHeader("Tanpa jenis", untyped.size, Brand.Outline) }
                    items(untyped, key = { "none_${it.id}" }) { m -> MeetingCard(m, data, processing[m.id], rec.recording && rec.meetingId == m.id) { open(nav, m, rec.recording && rec.meetingId == m.id) } }
                }
            } else {
                items(visible, key = { it.id }) { m -> MeetingCard(m, data, processing[m.id], rec.recording && rec.meetingId == m.id) { open(nav, m, rec.recording && rec.meetingId == m.id) } }
            }
        }
    }

    if (showUpdate) UpdateDialog(onDismiss = { showUpdate = false })
}

private fun open(nav: NavController, m: Meeting, recording: Boolean) {
    nav.navigate(if (recording) "record" else "meeting/${m.id}")
}

@Composable
private fun TypeFilterRow(data: HomeData, filter: String?, onFilter: (String?) -> Unit) {
    val untypedCount = data.meetings.count { m -> m.types.none { id -> data.types.any { it.id == id } } }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(selected = filter == null, onClick = { onFilter(null) }, label = { Text("Semua · ${data.meetings.size}") })
        }
        items(data.types, key = { it.id }) { t ->
            val n = data.meetings.count { t.id in it.types }
            val c = typeColor(t.color)
            FilterChip(
                selected = filter == t.id,
                onClick = { onFilter(if (filter == t.id) null else t.id) },
                label = { Text("${t.name} · $n") },
                leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(c)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.copy(alpha = 0.16f)),
            )
        }
        if (untypedCount > 0) item {
            FilterChip(selected = filter == NO_TYPE, onClick = { onFilter(if (filter == NO_TYPE) null else NO_TYPE) }, label = { Text("Tanpa jenis · $untypedCount") })
        }
    }
}

@Composable
private fun GroupHeader(name: String, count: Int, color: Color) {
    Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
        Spacer(Modifier.width(6.dp))
        Text("$count", style = MaterialTheme.typography.labelLarge, color = Brand.Muted)
    }
}

@Composable
private fun MeetingCard(m: Meeting, data: HomeData, state: ProcessState?, recording: Boolean, onClick: () -> Unit) {
    val (status, statusColor) = when {
        recording -> "● Sedang direkam" to Brand.Red
        state is ProcessState.Running -> "Sedang diproses…" to Brand.Blue
        m.id in data.minutes -> "✓ Notulen siap" to Brand.Green
        m.id in data.transcripts -> "Transkrip siap" to Brand.Blue
        else -> "Belum diproses" to Brand.Muted
    }
    GlassCard(onClick = onClick, padding = 14) {
        Text(m.title.ifBlank { "(tanpa judul)" }, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(
            "${shortDate(m.date)} · ${m.startTime} · ${formatDurationShort(m.durationMs)}",
            style = MaterialTheme.typography.bodySmall, color = Brand.Muted,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val types = m.types.mapNotNull { id -> data.types.firstOrNull { it.id == id } }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                types.take(3).forEach { TypeTag(it) }
                if (types.size > 3) Text("+${types.size - 3}", style = MaterialTheme.typography.labelSmall, color = Brand.Muted)
            }
            Text(status, style = MaterialTheme.typography.labelMedium, color = statusColor, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun EmptyState(onRecord: () -> Unit, onImport: () -> Unit) {
    GlassCard(padding = 24) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Brand.BlueLight).align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Mic, null, tint = Brand.Blue, modifier = Modifier.size(30.dp)) }
        Spacer(Modifier.height(14.dp))
        Text("Belum ada rapat", style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(6.dp))
        Text(
            "Tekan Rekam rapat saat rapat dimulai. Setelah selesai, AI membuat transkrip, ringkasan, dan notulen.",
            style = MaterialTheme.typography.bodyMedium, color = Brand.Muted,
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = onRecord) { Text("Rekam rapat") }
            TextButton(onClick = onImport) { Text("Impor rekaman") }
        }
    }
}

/** Salin audio dari penyimpanan HP menjadi rapat baru. */
private fun importAudio(ctx: Context, uri: Uri): String {
    val app = NotulenApp.instance
    var displayName = "audio"
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) displayName = c.getString(0) ?: displayName
    }
    val mime = normalizeAudioMime(ctx.contentResolver.getType(uri) ?: "", displayName)
    var ext = displayName.substringAfterLast('.', "").lowercase()
    if (ext.isEmpty() || ext.length > 5) ext = extensionForMime(mime)
    val now = nowStamp()
    var m = Meeting(
        id = now.id, date = now.date, startTime = now.time,
        title = displayName.substringBeforeLast('.').ifBlank { "Rapat impor" },
        audioFile = "rekaman.$ext", audioMime = mime,
    )
    val dest = File(app.repo.audioPath(m).toString())
    val input = ctx.contentResolver.openInputStream(uri) ?: throw IllegalStateException("File tidak bisa dibuka")
    input.use { inp -> dest.outputStream().use { out -> inp.copyTo(out) } }
    runCatching {
        val r = MediaMetadataRetriever()
        r.setDataSource(dest.absolutePath)
        m = m.copy(durationMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
        r.release()
    }
    app.repo.save(m)
    return m.id
}
