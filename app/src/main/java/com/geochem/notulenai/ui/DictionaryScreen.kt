package com.geochem.notulenai.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.geochem.notulenai.NotulenApp
import com.geochem.notulenai.core.DictSource
import com.geochem.notulenai.core.Dictionary
import com.geochem.notulenai.core.DictionaryEntry
import android.provider.ContactsContract
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kamus ejaan: nama dan istilah yang harus ditulis benar oleh AI. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DictionaryScreen(nav: NavController) {
    val ctx = LocalContext.current
    val app = NotulenApp.instance
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(listOf<DictionaryEntry>()) }
    var input by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<DictionaryEntry?>(null) }
    LaunchedEffect(Unit) { entries = withContext(Dispatchers.IO) { app.repo.loadDictionary() } }

    fun update(list: List<DictionaryEntry>) {
        entries = list
        scope.launch(Dispatchers.IO) { app.repo.saveDictionary(list) }
    }
    fun addManual() {
        val terms = input.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        var list = entries
        for (t in terms) list = Dictionary.add(list, t, DictSource.MANUAL)
        update(list)
        input = ""
    }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        val name = uri?.let {
            ctx.contentResolver.query(it, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } ?: return@rememberLauncherForActivityResult
        update(Dictionary.add(entries, name, DictSource.CONTACT))
        Toast.makeText(ctx, "\"$name\" ditambahkan", Toast.LENGTH_SHORT).show()
    }

    val groups = listOf(
        "Istilah & nama Anda" to entries.filter { it.source == DictSource.MANUAL },
        "Dari koreksi Anda" to entries.filter { it.source == DictSource.CORRECTION },
        "Peserta rapat" to entries.filter { it.source == DictSource.PARTICIPANT },
        "Dari kontak" to entries.filter { it.source == DictSource.CONTACT },
    )

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") } },
                title = { Text("Kamus ejaan") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "AI memakai ejaan di sini untuk nama orang, tempat, dan istilah. Kamus keyboard HP tidak bisa dibaca aplikasi lain, jadi Notulen AI belajar sendiri dari koreksi Anda, nama peserta, dan kontak yang Anda pilih. Semua hanya tersimpan di HP ini.",
                    style = MaterialTheme.typography.bodyMedium, color = Brand.Muted,
                )
            }
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = input, onValueChange = { input = it },
                            label = { Text("Tambah istilah atau nama") },
                            placeholder = { Text("Pisahkan dengan koma") },
                            singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { addManual() }),
                        )
                        IconButton(onClick = { addManual() }, enabled = input.isNotBlank()) { Icon(Icons.Rounded.Add, "Tambah", tint = Brand.Blue) }
                    }
                    Row {
                        TextButton(onClick = { contactPicker.launch(null) }) {
                            Icon(Icons.Rounded.Contacts, null); Spacer(Modifier.width(6.dp)); Text("Pilih dari kontak")
                        }
                        TextButton(onClick = {
                            var list = entries
                            for (t in Dictionary.SURVEY_SAMPLE) list = Dictionary.add(list, t, DictSource.MANUAL)
                            update(list)
                        }) { Text("Muat contoh istilah survei") }
                    }
                }
            }
            for ((title, list) in groups) {
                if (list.isEmpty()) continue
                item {
                    Column {
                        SectionLabel("$title · ${list.size}")
                        GlassCard {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (e in list.sortedByDescending { it.count }) {
                                    InputChip(
                                        selected = false,
                                        onClick = { removing = e },
                                        label = { Text(if (e.wrong.isNotBlank()) "${e.term}  (bukan ${e.wrong})" else e.term) },
                                        trailingIcon = { Icon(Icons.Rounded.Close, "Hapus ${e.term}", Modifier.size(16.dp)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (entries.isEmpty()) item {
                Text("Kamus masih kosong. Isinya bertambah sendiri saat Anda mengisi peserta atau mengoreksi notulen.", color = Brand.Muted)
            }
            item { Spacer(Modifier.height(8.dp).fillMaxWidth()) }
        }
    }
    removing?.let { e ->
        ConfirmDialog(
            title = "Hapus \"${e.term}\"?",
            message = "AI tidak lagi diberi petunjuk ejaan ini.",
            confirm = "Hapus",
            destructive = true,
            onDismiss = { removing = null },
        ) {
            removing = null
            update(Dictionary.remove(entries, e.term))
        }
    }
}

