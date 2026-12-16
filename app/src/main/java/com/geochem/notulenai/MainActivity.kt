package com.geochem.notulenai

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.geochem.notulenai.ui.AboutScreen
import com.geochem.notulenai.ui.AppBackground
import com.geochem.notulenai.ui.DictionaryScreen
import com.geochem.notulenai.ui.HomeScreen
import com.geochem.notulenai.ui.MeetingScreen
import com.geochem.notulenai.ui.NotulenTheme
import com.geochem.notulenai.ui.RecordScreen
import com.geochem.notulenai.ui.SettingsScreen
import com.geochem.notulenai.ui.TypesScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_RECORDER = "recorder"
        /** Diikuti id rapat, mis. "meeting:20261216_101500". */
        const val OPEN_MEETING = "meeting:"
        private const val OPEN_HOME = "home"
    }

    private var pendingOpen by mutableStateOf<String?>(null)
    private var importing by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as NotulenApp
        pendingOpen = intent?.getStringExtra(EXTRA_OPEN)
        // Saat layar diputar (savedInstanceState ada), file jangan diimpor dua kali
        if (savedInstanceState == null) handleSharedAudio(intent)
        app.updates.autoCheckIfDue()

        setContent {
            val glass by app.settings.glass.collectAsStateWithLifecycle()
            NotulenTheme(glass) {
                AppBackground {
                    val nav = rememberNavController()
                    LaunchedEffect(pendingOpen) {
                        val open = pendingOpen ?: return@LaunchedEffect
                        pendingOpen = null
                        when {
                            open == OPEN_RECORDER -> if (nav.currentDestination?.route != "record") nav.navigate("record")
                            open == OPEN_HOME -> nav.popBackStack("home", inclusive = false)
                            open.startsWith(OPEN_MEETING) -> {
                                val id = open.removePrefix(OPEN_MEETING)
                                if (id.isNotEmpty()) nav.navigate("meeting/$id") { popUpTo("home") }
                            }
                        }
                    }
                    if (importing > 0) AlertDialog(
                        onDismissRequest = {},
                        confirmButton = {},
                        title = { Text("Mengimpor rekaman") },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(24.dp))
                                Spacer(Modifier.width(16.dp))
                                Text(if (importing > 1) "Menyalin $importing file…" else "Menyalin file audio…")
                            }
                        },
                    )
                    NavHost(navController = nav, startDestination = "home") {
                        composable("home") { HomeScreen(nav) }
                        composable("record") { RecordScreen(nav) }
                        composable("meeting/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                            MeetingScreen(nav, it.arguments?.getString("id").orEmpty())
                        }
                        composable("types") { TypesScreen(nav) }
                        composable("dictionary") { DictionaryScreen(nav) }
                        composable("settings") { SettingsScreen(nav) }
                        composable("about") { AboutScreen(nav) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_OPEN)?.let { pendingOpen = it }
        handleSharedAudio(intent)
    }

    /** File audio dari menu "Bagikan" atau "Buka dengan": jadikan rapat baru. */
    private fun handleSharedAudio(intent: Intent?) {
        val uris = AudioImport.urisFrom(intent)
        if (uris.isEmpty()) return
        importing = uris.size
        lifecycleScope.launch {
            val ids = mutableListOf<String>()
            var skipped = 0
            var failed = 0
            for (uri in uris) {
                try {
                    val id = withContext(Dispatchers.IO) {
                        if (AudioImport.isAudio(this@MainActivity, uri)) AudioImport.import(this@MainActivity, uri) else null
                    }
                    if (id != null) ids += id else skipped++
                } catch (e: Exception) {
                    failed++
                }
            }
            importing = 0
            (application as NotulenApp).notifyChanged()
            val msg = buildList {
                if (ids.size > 1) add("${ids.size} rekaman diimpor")
                if (skipped > 0) add("$skipped file dilewati karena bukan audio")
                if (failed > 0) add("$failed file gagal dibaca")
            }.joinToString(". ")
            if (msg.isNotEmpty()) Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
            pendingOpen = when (ids.size) {
                0 -> null
                1 -> OPEN_MEETING + ids[0]
                else -> OPEN_HOME
            }
        }
    }
}
