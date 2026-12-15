package com.geochem.notulenai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.core.MeetingType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kelola jenis rapat: tambah, ubah nama/warna, hapus. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TypesScreen(nav: NavController) {
    val app = NotulenApp.instance
    val scope = rememberCoroutineScope()
    val version by app.dataVersion.collectAsState()
    var types by remember { mutableStateOf(listOf<MeetingType>()) }
    var counts by remember { mutableStateOf(mapOf<String, Int>()) }
    var editing by remember { mutableStateOf<MeetingType?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<MeetingType?>(null) }

    LaunchedEffect(version) {
        withContext(Dispatchers.IO) {
            val t = app.repo.loadTypes()
            val ms = app.repo.list()
            types = t
            counts = t.associate { type -> type.id to ms.count { type.id in it.types } }
        }
    }
    fun save(list: List<MeetingType>) {
        types = list
        scope.launch {
            withContext(Dispatchers.IO) { app.repo.saveTypes(list) }
            app.notifyChanged()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") } },
                title = { Text("Jenis rapat") },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { creating = true }, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("Jenis baru") })
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 100.dp),
        ) {
            item {
                Text(
                    "Kelompokkan rapat sesuai kebutuhan Anda. Satu rapat boleh punya beberapa jenis.",
                    style = MaterialTheme.typography.bodyMedium, color = Brand.Muted, modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            item {
                GlassCard(padding = 0) {
                    if (types.isEmpty()) Text("Belum ada jenis rapat.", color = Brand.Muted, modifier = Modifier.padding(16.dp))
                    for (t in types) {
                        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(typeColor(t.color)))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.name, style = MaterialTheme.typography.bodyLarge)
                                Text("${counts[t.id] ?: 0} rapat", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                            }
                            IconButton(onClick = { editing = t }) { Icon(Icons.Rounded.Edit, "Ubah", tint = Brand.Muted) }
                            IconButton(onClick = { deleting = t }) { Icon(Icons.Rounded.Delete, "Hapus", tint = Brand.Muted) }
                        }
                    }
                }
            }
        }
    }

    if (creating) TypeEditDialog(null, types, onDismiss = { creating = false }) { t ->
        creating = false
        save(types + t)
    }
    editing?.let { e ->
        TypeEditDialog(e, types, onDismiss = { editing = null }) { t ->
            editing = null
            save(types.map { if (it.id == t.id) t else it })
        }
    }
    deleting?.let { d ->
        val n = counts[d.id] ?: 0
        ConfirmDialog(
            title = "Hapus jenis \"${d.name}\"?",
            message = if (n > 0) "$n rapat memakai jenis ini. Rapatnya tetap ada; hanya label \"${d.name}\" yang dilepas." else "Jenis ini belum dipakai rapat mana pun.",
            confirm = "Hapus",
            destructive = true,
            onDismiss = { deleting = null },
        ) {
            deleting = null
            scope.launch {
                withContext(Dispatchers.IO) { app.repo.deleteType(d.id) }
                app.notifyChanged()
            }
        }
    }
}
