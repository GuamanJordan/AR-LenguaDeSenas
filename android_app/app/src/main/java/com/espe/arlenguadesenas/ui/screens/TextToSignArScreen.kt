package com.espe.arlenguadesenas.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.espe.arlenguadesenas.domain.model.LsecVocabulary
import com.espe.arlenguadesenas.speech.SpeechRecognizerHelper
import com.espe.arlenguadesenas.ui.components.ArViewContainer
import com.espe.arlenguadesenas.ui.components.AvatarControlsBar
import com.espe.arlenguadesenas.ui.components.SpeechInputBar
import kotlinx.coroutines.delay

/** Tiempo base que dura cada seña de una secuencia, a velocidad normal. */
private const val SIGN_DURATION_MS = 2600L

/**
 * Pantalla de Texto/Voz a Señas (LSEC).
 * El usuario escribe o dicta una frase; se convierte en una secuencia de señas del
 * vocabulario y la mano 3D las reproduce una tras otra, con pausa, repetir y velocidad.
 */
@Composable
fun TextToSignArScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    var activeGloss by remember { mutableStateOf("HOLA") }
    var sequence by remember { mutableStateOf(listOf("HOLA")) }
    var playToken by remember { mutableStateOf(0) }
    var replayKey by remember { mutableStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1.0f) }
    var message by remember { mutableStateOf<String?>(null) }
    var isListening by remember { mutableStateOf(false) }

    // Reproduce la secuencia seña por seña; respeta pausa y velocidad.
    LaunchedEffect(playToken) {
        for (gloss in sequence) {
            activeGloss = gloss
            replayKey++
            var elapsed = 0L
            while (elapsed < SIGN_DURATION_MS) {
                delay(100)
                if (isPlaying) elapsed += (100 * speed).toLong()
            }
        }
    }

    fun playSequence(glosses: List<String>) {
        sequence = glosses
        isPlaying = true
        playToken++
    }

    fun handleText(text: String) {
        val result = LsecVocabulary.translate(text)
        if (result.signs.isEmpty()) {
            message = "Todavía no tengo esa seña. Prueba con: Hola, Gracias, Por favor, Ayuda."
            return
        }
        message = if (result.unknownWords.isEmpty()) {
            null
        } else {
            "Sin seña por ahora: " + result.unknownWords.joinToString(", ")
        }
        playSequence(result.signs.map { it.gloss })
    }

    val recognizer = remember(context) {
        SpeechRecognizerHelper(
            context = context,
            onTextResult = { text ->
                isListening = false
                if (text.isBlank()) {
                    message = "No se entendió. Intenta de nuevo o escribe el mensaje."
                } else {
                    handleText(text)
                }
            },
            onError = {
                isListening = false
                message = "No se pudo escuchar. Intenta de nuevo o escribe el mensaje."
            }
        )
    }
    DisposableEffect(recognizer) {
        onDispose { recognizer.destroy() }
    }

    fun startVoice() {
        if (!recognizer.isAvailable) {
            message = "Este teléfono no tiene dictado por voz. Escribe el mensaje."
            return
        }
        isListening = true
        message = "Escuchando…"
        recognizer.startListening()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoice()
        } else {
            message = "Sin permiso de micrófono. Puedes escribir el mensaje."
        }
    }

    fun onMicClick() {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startVoice() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Visor 3D interactivo 360°
        ArViewContainer(
            activeGloss = activeGloss,
            isPlaying = isPlaying,
            speed = speed,
            replayKey = replayKey,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Barra superior con regreso y vocabulario
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color(0xEE12141A))
                .statusBarsPadding()
                .padding(top = 8.dp, bottom = 6.dp, start = 8.dp, end = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Regresar al menú principal",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = "Seña: $activeGloss",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
                if (sequence.size > 1) {
                    val position = (sequence.indexOf(activeGloss) + 1).coerceAtLeast(1)
                    Text(
                        text = "$position de ${sequence.size}",
                        color = Color(0xFFB8B8B8),
                        fontSize = 14.sp
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LsecVocabulary.signs.forEach { sign ->
                    val isSelected = sign.gloss == activeGloss
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0x33FFFFFF),
                        modifier = Modifier.clickable {
                            message = null
                            playSequence(listOf(sign.gloss))
                        }
                    ) {
                        Text(
                            text = sign.gloss,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // 3. Mensajes, controles y entrada de texto o voz
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            message?.let { text ->
                Surface(
                    color = Color(0xEE1E1E1E),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .fillMaxWidth()
                ) {
                    Text(
                        text = text,
                        color = Color.White,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            AvatarControlsBar(
                isPlaying = isPlaying,
                currentSpeed = speed,
                onTogglePlay = { isPlaying = !isPlaying },
                onRepeat = {
                    // Repite la secuencia completa desde la primera seña
                    playSequence(sequence)
                },
                onSpeedChange = { newSpeed -> speed = newSpeed }
            )

            SpeechInputBar(
                onSendText = { text ->
                    if (text.isNotBlank()) handleText(text)
                },
                onStartVoice = { if (!isListening) onMicClick() },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
    }
}
