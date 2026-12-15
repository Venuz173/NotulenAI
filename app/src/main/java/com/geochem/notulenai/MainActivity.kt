package com.geochem.notulenai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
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

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_RECORDER = "recorder"
    }

    private var pendingOpen by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as NotulenApp
        pendingOpen = intent?.getStringExtra(EXTRA_OPEN)
        app.updates.autoCheckIfDue()

        setContent {
            val glass by app.settings.glass.collectAsStateWithLifecycle()
            NotulenTheme(glass) {
                AppBackground {
                    val nav = rememberNavController()
                    LaunchedEffect(pendingOpen) {
                        if (pendingOpen == OPEN_RECORDER) {
                            pendingOpen = null
                            if (nav.currentDestination?.route != "record") nav.navigate("record")
                        }
                    }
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
    }
}
