package com.espe.arlenguadesenas.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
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
import androidx.compose.material.icons.filled.ViewInAr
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
private const val SIGN_DURATION_MS = 2200L

/**
 * Pantalla de Texto/Voz a Señas 3D (LSEC).
 * El usuario escribe o dicta una frase; se convierte en una secuencia de señas del vocabulario
 * y el avatar humano 3D (54 huesos) las reproduce una tras otra, con pausa, repetir y velocidad.
 * Puede verse en modo Realidad Aumentada sobre la cámara (anclaje por toque) o en modo Estudio 3D.
 */
@Composable
fun TextToSignArScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    var isArModeEnabled by remember { mutableStateOf(hasCameraPermission) }
    var activeGloss by remember { mutableStateOf("HOLA") }
    var sequence by remember { mutableStateOf(listOf("HOLA")) }
    var playToken by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1.0f) }
    var repeatTrigger by remember { mutableIntStateOf(0) }
    var isListening by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // Reproduce la secuencia seña por seña; respeta pausa y velocidad.
    LaunchedEffect(playToken) {
        if (playToken == 0) return@LaunchedEffect
        for (gloss in sequence) {
            activeGloss = gloss
            repeatTrigger += 1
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
        playToken += 1
    }

    fun handleText(rawText: String, fromVoice: Boolean = false) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return
        val result = LsecVocabulary.translate(trimmed)
        val heard = if (fromVoice) "Voz reconocida: \"$trimmed\"" else null
        if (result.signs.isEmpty()) {
            message = listOfNotNull(
                heard,
                "Todavía no tengo esa seña. Prueba con: Hola, Gracias, Por favor, Ayuda."
            ).joinToString("\n")
            return
        }
        val unknown = if (result.unknownWords.isEmpty()) null
        else "Sin seña por ahora: " + result.unknownWords.joinToString(", ")
        message = listOfNotNull(heard, unknown).joinToString("\n").ifEmpty { null }
        playSequence(result.signs.map { it.gloss })
    }

    val speechHelper = remember(context) {
        SpeechRecognizerHelper(
            context = context,
            onTextResult = { recognized ->
                isListening = false
                if (recognized.isNotBlank()) {
                    handleText(recognized, fromVoice = true)
                } else {
                    message = "No se entendió. Intenta de nuevo o escribe el mensaje."
                }
            },
            onError = { errorMsg ->
                isListening = false
                message = errorMsg
            },
            onPartialResult = { partial ->
                message = "Escuchando: \"$partial\""
            },
            onListeningChanged = { listening ->
                isListening = listening
            }
        )
    }

    // Respaldo: si el teléfono no permite el reconocedor directo, se abre el dictado del sistema.
    val speechIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val recognized = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (recognized.isNotEmpty()) {
                handleText(recognized, fromVoice = true)
            } else {
                message = "No se entendió. Intenta de nuevo o escribe el mensaje."
            }
        } else if (message == "Escuchando…") {
            message = null
        }
    }

    fun startVoiceCapture() {
        if (isListening) {
            speechHelper.stopListening()
            message = "Procesando voz…"
            return
        }
        message = "Escuchando…"
        val started = speechHelper.startListening()
        if (!started) {
            try {
                speechIntentLauncher.launch(speechHelper.buildRecognizeIntent())
            } catch (_: ActivityNotFoundException) {
                isListening = false
                message = "Este teléfono no tiene dictado por voz. Escribe el mensaje."
            }
        }
    }

    DisposableEffect(speechHelper) {
        onDispose { speechHelper.destroy() }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        isArModeEnabled = granted
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceCapture()
        } else {
            message = "Sin permiso de micrófono. Puedes escribir el mensaje."
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Avatar 3D interactivo 360° (modo RA sobre cámara o Estudio 3D)
        ArViewContainer(
            activeGloss = activeGloss,
            isPlaying = isPlaying,
            speed = speed,
            repeatTrigger = repeatTrigger,
            isArModeEnabled = isArModeEnabled,
            hasCameraPermission = hasCameraPermission,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Barra superior: regreso, seña actual, selector RA/Estudio y vocabulario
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Regresar al menú principal",
                            tint = Color.White
                        )
                    }
                    Column {
                        Text(
                            text = "Seña: $activeGloss",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFFFCC80),
                            maxLines = 1
                        )
                        if (sequence.size > 1) {
                            val position = (sequence.indexOf(activeGloss) + 1).coerceAtLeast(1)
                            Text(
                                text = "$position de ${sequence.size}",
                                color = Color(0xFFB8B8B8),
                                fontSize = 14.sp
                            )
                        }
                    }
                }

                Surface(
                    color = if (isArModeEnabled && hasCameraPermission) Color(0xFF00897B) else Color(0x33FFFFFF),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable {
                        if (!isArModeEnabled) {
                            if (hasCameraPermission) {
                                isArModeEnabled = true
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        } else {
                            isArModeEnabled = false
                        }
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.ViewInAr,
                            contentDescription = "Alternar modo Realidad Aumentada",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isArModeEnabled && hasCameraPermission) "RA Cámara" else "Estudio 3D",
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            if (isArModeEnabled && hasCameraPermission) {
                Text(
                    text = "Toca la pantalla para ubicar al avatar",
                    color = Color(0xFFB8B8B8),
                    fontSize = 14.sp
                )
            }

            // Vocabulario del MVP: tocar una seña la reproduce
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
                        shape = RoundedCornerShape(16.dp),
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
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
            ) {
                message?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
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
                    onSendText = { text -> handleText(text) },
                    onStartVoice = {
                        val grantedNow = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (grantedNow) {
                            startVoiceCapture()
                        } else {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    isListening = isListening,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
    }
}
