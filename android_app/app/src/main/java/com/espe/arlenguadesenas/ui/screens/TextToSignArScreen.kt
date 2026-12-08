package com.espe.arlenguadesenas.ui.screens

import com.espe.arlenguadesenas.ui.components.LsecIcon
import com.espe.arlenguadesenas.R
import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import com.espe.arlenguadesenas.ar.AvatarCameraSupport
import com.espe.arlenguadesenas.ar.checkAvatarCameraSupport
import com.espe.arlenguadesenas.ui.components.AvatarCameraInfo
import com.espe.arlenguadesenas.ui.components.LsecBadge
import com.espe.arlenguadesenas.ui.components.rememberAvatarCameraSupport
import com.espe.arlenguadesenas.domain.model.LsecVocabulary
import com.espe.arlenguadesenas.speech.SpeechRecognizerHelper
import com.espe.arlenguadesenas.ui.components.ArViewContainer
import com.espe.arlenguadesenas.ui.components.AvatarControlsBar
import com.espe.arlenguadesenas.ui.components.SpeechInputBar
import com.espe.arlenguadesenas.ui.components.LsecPanelShape
import com.espe.arlenguadesenas.ui.components.LsecTopBar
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
fun TextToSignArScreen(openCameraInitially: Boolean = false, onBack: () -> Unit) {
    val context = LocalContext.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraSupport by rememberAvatarCameraSupport()
    var isArModeEnabled by remember { mutableStateOf(false) }
    var isCameraStreaming by remember { mutableStateOf(false) }
    var hasAvatarFrame by remember { mutableStateOf(false) }
    var cameraProblem by remember { mutableStateOf<String?>(null) }
    var showCameraInfo by remember { mutableStateOf(false) }
    var activeGloss by remember { mutableStateOf("HOLA") }
    var sequence by remember { mutableStateOf(listOf("HOLA")) }
    var sequencePosition by remember { mutableIntStateOf(0) }
    var playToken by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1.0f) }
    var repeatTrigger by remember { mutableIntStateOf(0) }
    var isListening by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // Reproduce la secuencia seña por seña; respeta pausa y velocidad.
    LaunchedEffect(playToken) {
        if (playToken == 0) return@LaunchedEffect
        for ((position, gloss) in sequence.withIndex()) {
            sequencePosition = position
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
        sequencePosition = 0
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
        cameraProblem = if (granted) null else
            "Falta el permiso de cámara. Puedes activarlo en los ajustes de esta app y seguir usando Estudio 3D."
    }

    fun openCamera() {
        val support = checkAvatarCameraSupport(context)
        if (!support.canOpen) {
            cameraProblem = support.explanation
            return
        }
        cameraProblem = null
        isCameraStreaming = false
        hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (hasCameraPermission) {
            isArModeEnabled = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(openCameraInitially) {
        if (openCameraInitially) openCamera()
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

    val cameraMode = isArModeEnabled && hasCameraPermission
    val activeLabel = LsecVocabulary.find(activeGloss)?.spanish ?: activeGloss

    Scaffold(topBar = { LsecTopBar("Texto o voz a señas", onBack) }) { insets ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets).imePadding()) {
            val viewerHeight = (maxHeight * 0.45f).coerceIn(210.dp, 420.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(activeLabel, style = MaterialTheme.typography.titleLarge)
                        if (sequence.size > 1) {
                            Text("${sequencePosition + 1} de ${sequence.size}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (cameraMode) {
                                isArModeEnabled = false
                                isCameraStreaming = false
                            } else {
                                showCameraInfo = true
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        LsecIcon(if (cameraMode) R.drawable.lsec_ic_studio else R.drawable.lsec_ic_camera, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (cameraMode) "Estudio 3D" else "Cámara RA")
                    }
                }
                if (cameraMode) {
                    LsecBadge(if (isCameraStreaming) "Cámara activa" else "Abriendo cámara…", emphasis = isCameraStreaming)
                    if (isCameraStreaming && hasAvatarFrame) {
                        Text("Toca el video para ubicar al avatar", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                cameraProblem?.let { error ->
                    Text(
                        error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (cameraSupport == AvatarCameraSupport.NoOpenGl) {
                    Text(cameraSupport.explanation, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Box(Modifier.fillMaxWidth().height(viewerHeight).clip(LsecPanelShape)) {
                        ArViewContainer(
                            activeGloss = activeGloss,
                            isPlaying = isPlaying,
                            speed = speed,
                            repeatTrigger = repeatTrigger,
                            isArModeEnabled = isArModeEnabled,
                            hasCameraPermission = hasCameraPermission,
                            onAvatarFirstFrame = { hasAvatarFrame = true },
                            onCameraStreaming = { isCameraStreaming = it },
                            onCameraFailure = { reason ->
                                isArModeEnabled = false
                                isCameraStreaming = false
                                cameraProblem = reason + " Puedes seguir en Estudio 3D."
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (!hasAvatarFrame) {
                            LsecBadge("Cargando avatar 3D…", modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LsecVocabulary.signs.forEach { sign ->
                        FilterChip(
                            selected = sign.gloss == activeGloss,
                            onClick = {
                                message = null
                                playSequence(listOf(sign.gloss))
                            },
                            label = { Text(sign.spanish) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                message?.let { status ->
                    val colors = MaterialTheme.colorScheme
                    Surface(
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                        color = if (isListening) colors.primaryContainer else colors.surfaceVariant,
                        shape = LsecPanelShape
                    ) {
                        Text(status, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }

                AvatarControlsBar(
                    isPlaying = isPlaying,
                    currentSpeed = speed,
                    onTogglePlay = { isPlaying = !isPlaying },
                    onRepeat = { playSequence(sequence) },
                    onSpeedChange = { speed = it }
                )

                SpeechInputBar(
                    onSendText = { handleText(it) },
                    onStartVoice = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            startVoiceCapture()
                        } else {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    isListening = isListening
                )
                Spacer(Modifier.height(4.dp))
            }
        }
    }
    if (showCameraInfo) {
        AvatarCameraInfo(cameraSupport, onDismiss = { showCameraInfo = false }) {
            showCameraInfo = false
            openCamera()
        }
    }
}
