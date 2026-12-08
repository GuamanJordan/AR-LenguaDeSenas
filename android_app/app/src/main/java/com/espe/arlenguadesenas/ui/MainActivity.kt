package com.espe.arlenguadesenas.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import com.espe.arlenguadesenas.speech.TextToSpeechHelper
import com.espe.arlenguadesenas.ui.screens.*
import com.espe.arlenguadesenas.ui.theme.ARLenguaDeSenasTheme

class MainActivity : ComponentActivity() {

    private lateinit var ttsHelper: TextToSpeechHelper
    private lateinit var settingsStore: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ttsHelper = TextToSpeechHelper(this)
        settingsStore = SettingsStore(this)

        setContent {
            ARLenguaDeSenasTheme {
                var currentScreen by remember { mutableStateOf("home") }

                var hasStartedHomeEntrance by remember { mutableStateOf(false) }

                // Manejar botón físico/gesto de retroceso del teléfono
                BackHandler(enabled = currentScreen != "home") {
                    currentScreen = "home"
                }

                when (currentScreen) {
                    "home" -> HomeScreen(
                        onNavigateToSignToText = { currentScreen = "sign_to_text" },
                        onNavigateToTextToSign = { currentScreen = "text_to_sign" },
                        onNavigateToDictionary = { currentScreen = "dictionary" },
                        onNavigateToSettings = { currentScreen = "settings" },
                        animateEntrance = !hasStartedHomeEntrance,
                        onEntranceStarted = { hasStartedHomeEntrance = true }
                    )
                    "sign_to_text" -> SignToTextScreen(
                        onBack = { currentScreen = "home" },
                        onSpeakResult = { text -> ttsHelper.speak(text) },
                        autoSpeak = settingsStore.autoSpeak,
                        hapticEnabled = settingsStore.hapticEnabled,
                        showTeamTools = settingsStore.teamToolsEnabled
                    )
                    "text_to_sign" -> TextToSignArScreen(
                        onBack = { currentScreen = "home" }
                    )
                    "dictionary" -> DictionaryScreen(
                        onBack = { currentScreen = "home" },
                        onSpeak = { text -> ttsHelper.speak(text) }
                    )
                    "settings" -> SettingsScreen(
                        store = settingsStore,
                        onBack = { currentScreen = "home" }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ttsHelper.shutdown()
    }
}
