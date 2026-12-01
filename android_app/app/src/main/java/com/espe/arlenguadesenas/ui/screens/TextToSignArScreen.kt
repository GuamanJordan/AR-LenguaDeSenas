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
import com.espe.arlenguadesenas.ArLsecApplication
import com.espe.arlenguadesenas.data.repository.LsecRepositoryImpl
import com.espe.arlenguadesenas.domain.usecase.TranslateTextToLsecUseCase
import com.espe.arlenguadesenas.speech.SpeechRecognizerHelper
import com.espe.arlenguadesenas.ui.components.ArViewContainer
import com.espe.arlenguadesenas.ui.components.AvatarControlsBar
import com.espe.arlenguadesenas.ui.components.SpeechInputBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pantalla de Texto/Voz a Señas 3D (LSEC).
 * Presenta el avatar humano 3D detallado (54 huesos articulados) con rotación 360°,
 * zoom táctil, modo Realidad Aumentada sobre cámara en vivo (con anclaje por toque)
 * o modo Estudio 3D, y reproducción cinemática de glosas LSEC (GioSEÑAS / CONADIS).
 */
@Composable
fun TextToSignArScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    var isArModeEnabled by remember { mutableStateOf(hasCameraPermission) }
    var activeGloss by remember { mutableStateOf("HOLA") }
    var glossQueue by remember { mutableStateOf<List<String>>(emptyList()) }
    var isPlaying by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1.0f) }
    var repeatTrigger by remember { mutableIntStateOf(0) }
    var isListening by remember { mutableStateOf(false) }
    var voiceStatusMessage by remember { mutableStateOf<String?>(null) }

    val translateUseCase = remember(context) {
        val db = (context.applicationContext as? ArLsecApplication)?.database
        db?.let {
            TranslateTextToLsecUseCase(LsecRepositoryImpl(it.glossDao(), it.historyDao()))
        }
    }

    fun submitTextForTranslation(rawText: String, fromVoice: Boolean = false) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return
        voiceStatusMessage = if (fromVoice) "Voz reconocida: \"$trimmed\"" else null
        coroutineScope.launch {
            val matched = translateUseCase?.invoke(trimmed).orEmpty()
            if (matched.isNotEmpty()) {
                val sequence = matched.map { it.lsecGloss }
                if (sequence.size > 1) {
                    glossQueue = sequence
                    isPlaying = true
                } else {
                    glossQueue = emptyList()
                    activeGloss = sequence.first()
                    isPlaying = true
                    repeatTrigger += 1
                }
            } else {
                glossQueue = emptyList()
                activeGloss = trimmed.uppercase()
                isPlaying = true
                repeatTrigger += 1
            }
        }
    }

    val speechHelper = remember(context) {
        SpeechRecognizerHelper(
            context = context,
            onTextResult = { recognized ->
                isListening = false
                if (recognized.isNotBlank()) {
                    submitTextForTranslation(recognized, fromVoice = true)
                } else {
                    voiceStatusMessage = "No se detectó voz"
                }
            },
            onError = { errorMsg ->
                isListening = false
                voiceStatusMessage = errorMsg
            },
            onPartialResult = { partial ->
                voiceStatusMessage = "Escuchando: \"$partial\""
            },
            onListeningChanged = { listening ->
                isListening = listening
            }
        )
    }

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
                submitTextForTranslation(recognized, fromVoice = true)
            } else {
                voiceStatusMessage = "No se detectó voz"
            }
        } else if (voiceStatusMessage == "Escuchando...") {
            voiceStatusMessage = null
        }
    }

    fun startVoiceCapture() {
        if (isListening) {
            speechHelper.stopListening()
            voiceStatusMessage = "Procesando voz..."
            return
        }
        voiceStatusMessage = "Escuchando..."
        val started = speechHelper.startListening()
        if (!started) {
            try {
                speechIntentLauncher.launch(speechHelper.buildRecognizeIntent())
            } catch (_: ActivityNotFoundException) {
                isListening = false
                voiceStatusMessage = "Reconocimiento de voz no disponible en este dispositivo"
            }
        }
    }

    DisposableEffect(speechHelper) {
        onDispose {
            speechHelper.destroy()
        }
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
        hasAudioPermission = granted
        if (granted) {
            startVoiceCapture()
        } else {
            voiceStatusMessage = "Permiso de micrófono requerido"
        }
    }

    // Reproducción secuencial cuando la frase se traduce a varias glosas LSEC
    LaunchedEffect(glossQueue, isPlaying, speed) {
        if (glossQueue.size > 1 && isPlaying) {
            for (gloss in glossQueue) {
                activeGloss = gloss
                repeatTrigger += 1
                delay((1800L / speed.coerceIn(0.25f, 2.0f)).toLong())
            }
            glossQueue = emptyList()
        }
    }

    // Saludos y expresiones oficiales de la Lengua de Señas Ecuatoriana (GioSEÑAS - CONADIS)
    val ecuadorianGreetings = remember {
        listOf(
            "HOLA",
            "BUENOS DÍAS",
            "BUENAS TARDES",
            "BUENAS NOCHES",
            "CHAO",
            "¿CÓMO ESTÁS?",
            "MUCHO GUSTO",
            "GRACIAS",
            "POR FAVOR",
            "DE NADA",
            "AYUDA",
            "SÍ",
            "NO",
            "TE QUIERO"
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Renderizador 3D Interactivo 360° (Modo RA sobre cámara o Estudio 3D)
        ArViewContainer(
            activeGloss = activeGloss,
            isPlaying = isPlaying,
            speed = speed,
            repeatTrigger = repeatTrigger,
            isArModeEnabled = isArModeEnabled,
            hasCameraPermission = hasCameraPermission,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Barra Superior Estilizada y Compacta con Botón de Regreso y Selector RA/Estudio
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
                    Text(
                        text = "Avatar 3D: $activeGloss",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFFFCC80),
                        maxLines = 1
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = if (isArModeEnabled && hasCameraPermission) {
                            Color(0xFF00897B)
                        } else {
                            Color(0x33FFFFFF)
                        },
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
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Default.ViewInAr,
                                contentDescription = "Alternar modo Realidad Aumentada",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isArModeEnabled && hasCameraPermission) "RA Cámara" else "Estudio 3D",
                                color = Color.White,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Surface(
                        color = Color(0x33FFFFFF),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = if (isArModeEnabled && hasCameraPermission) "Tocar: ubicar" else "360° táctil",
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Carrusel de Saludos Ecuatorianos LSEC (GioSEÑAS)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ecuadorianGreetings.forEach { sign ->
                    val isSelected = sign.equals(activeGloss, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0x33FFFFFF),
                        modifier = Modifier.clickable {
                            glossQueue = emptyList()
                            activeGloss = sign
                            isPlaying = true
                            repeatTrigger += 1
                        }
                    ) {
                        Text(
                            text = sign,
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // 3. Controles Inferiores sobre superficie accesible de alto contraste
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
                voiceStatusMessage?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }

                AvatarControlsBar(
                    isPlaying = isPlaying,
                    currentSpeed = speed,
                    onTogglePlay = { isPlaying = !isPlaying },
                    onRepeat = {
                        isPlaying = true
                        repeatTrigger += 1
                    },
                    onSpeedChange = { newSpeed -> speed = newSpeed }
                )

                SpeechInputBar(
                    onSendText = { text -> submitTextForTranslation(text) },
                    onStartVoice = {
                        val grantedNow = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        hasAudioPermission = grantedNow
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
