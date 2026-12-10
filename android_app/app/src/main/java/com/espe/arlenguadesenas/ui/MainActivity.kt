package com.espe.arlenguadesenas.ui

import android.app.ActivityManager
import android.os.Bundle
import android.util.Log
import com.espe.arlenguadesenas.ar.Avatar3DAssetCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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

                LaunchedEffect(Unit) {
                    val device = getSystemService(ActivityManager::class.java)
                    if (device == null || device.isLowRamDevice ||
                        device.deviceConfigurationInfo.reqGlEsVersion < 0x00030000
                    ) return@LaunchedEffect
                    // Deja que aparezca Inicio antes de preparar la malla fuera del hilo de interfaz.
                    delay(500)
                    withContext(Dispatchers.Default) {
                        try {
                            Avatar3DAssetCache.getOrLoad(applicationContext)
                        } catch (error: Exception) {
                            Log.d("LsecAvatarTiming", "No se pudo preparar la malla por adelantado", error)
                        }
                    }
                }

                // Manejar botón físico/gesto de retroceso del teléfono
                BackHandler(enabled = currentScreen != "home") {
                    currentScreen = if (currentScreen == "training_lab") "settings" else "home"
                }

                when (currentScreen) {
                    "home" -> HomeScreen(
                        onNavigateToSignToText = { currentScreen = "sign_to_text" },
                        onNavigateToTextToSign = { currentScreen = "text_to_sign" },
                        onNavigateToCamera = { currentScreen = "avatar_camera" },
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
                        showTeamTools = settingsStore.teamToolsEnabled,
                        onOpenTrainingLab = { currentScreen = "training_lab" }
                    )
                    "text_to_sign", "avatar_camera" -> TextToSignArScreen(
                        openCameraInitially = currentScreen == "avatar_camera",
                        onBack = { currentScreen = "home" }
                    )
                    "dictionary" -> DictionaryScreen(
                        onBack = { currentScreen = "home" },
                        onSpeak = { text -> ttsHelper.speak(text) }
                    )
                    "settings" -> SettingsScreen(
                        store = settingsStore,
                        onBack = { currentScreen = "home" },
                        onOpenTrainingLab = { currentScreen = "training_lab" }
                    )
                    "training_lab" -> TrainingLabScreen(
                        onBack = { currentScreen = "settings" }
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
