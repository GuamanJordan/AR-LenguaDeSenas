package com.espe.arlenguadesenas.ui.screens

import com.espe.arlenguadesenas.R
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.espe.arlenguadesenas.ar.AnchorPosition
import com.espe.arlenguadesenas.ar.Hand3DViewer
import com.espe.arlenguadesenas.domain.model.LsecVocabulary
import com.espe.arlenguadesenas.ui.components.*
import com.espe.arlenguadesenas.vision.HandLandmarkerHelper
import com.espe.arlenguadesenas.vision.LsecTrainingManager
import com.espe.arlenguadesenas.vision.TemporalVotingBuffer

@Composable
fun SignToTextScreen(
    onBack: () -> Unit,
    onSpeakResult: (String) -> Unit,
    autoSpeak: Boolean = false,
    hapticEnabled: Boolean = true,
    showTeamTools: Boolean = false
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPermission = it
    }

    Scaffold(topBar = { LsecTopBar("Señas a texto", onBack) }) { insets ->
        if (hasCameraPermission) {
            RecognitionContent(
                onSpeakResult = onSpeakResult,
                autoSpeak = autoSpeak,
                hapticEnabled = hapticEnabled,
                showTeamTools = showTeamTools,
                modifier = Modifier.padding(insets)
            )
        } else {
            BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
                val illustrationHeight = (maxHeight * 0.36f).coerceIn(165.dp, 300.dp)
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Permite usar la cámara", style = MaterialTheme.typography.headlineLarge)
                    Text("La cámara detecta tus manos para reconocer una seña.")
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(illustrationHeight),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = LsecPanelShape
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            LsecIcon(R.drawable.lsec_ic_camera_permission, null, Modifier.size(86.dp))
                        }
                    }
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        LsecIcon(R.drawable.lsec_ic_camera, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Permitir cámara")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecognitionContent(
    onSpeakResult: (String) -> Unit,
    autoSpeak: Boolean,
    hapticEnabled: Boolean,
    showTeamTools: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    var useFrontCamera by remember { mutableStateOf(false) }
    var showTests by remember { mutableStateOf(false) }
    var showTraining by remember { mutableStateOf(false) }
    var detectedGloss by remember { mutableStateOf<String?>(null) }
    var previewGloss by remember { mutableStateOf<String?>(null) }
    var confidence by remember { mutableFloatStateOf(0f) }
    var landmarks by remember { mutableStateOf(FloatArray(63)) }
    var handPresent by remember { mutableStateOf(false) }
    val voting = remember { TemporalVotingBuffer(windowSize = 5) }

    val analyzer = remember(context) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        HandLandmarkerHelper(context, isFrontCamera = useFrontCamera) { points, prediction, probability, _ ->
            mainExecutor.execute {
                landmarks = points
                handPresent = points.any { it != 0f }
                if (!showTests && handPresent && probability >= 0.45f) {
                    val smoothed = voting.addPrediction(prediction)
                    if (LsecVocabulary.find(smoothed) != null) {
                        detectedGloss = smoothed
                        confidence = probability
                    }
                }
            }
        }
    }
    val trainer = remember(context, analyzer, showTeamTools) {
        if (showTeamTools) {
            LsecTrainingManager(context, analyzer.neuralClassifier).also { analyzer.trainingManager = it }
        } else {
            null
        }
    }

    LaunchedEffect(useFrontCamera) {
        analyzer.isFrontCamera = useFrontCamera
    }
    LaunchedEffect(detectedGloss) {
        val gloss = detectedGloss
        if (gloss != null && handPresent) {
            if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (autoSpeak) onSpeakResult(gloss)
        }
    }

    val displayedGloss = if (showTests) previewGloss else detectedGloss
    val displayedLabel = displayedGloss?.let { LsecVocabulary.find(it)?.spanish }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val cameraHeight = (maxHeight * 0.57f).coerceIn(190.dp, 440.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    useFrontCamera = !useFrontCamera
                    handPresent = false
                },
                modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)
            ) {
                LsecIcon(R.drawable.lsec_ic_camera_switch, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Cambiar cámara")
            }

            Box(Modifier.fillMaxWidth().height(cameraHeight).clip(LsecPanelShape)) {
                CameraPreview(useFrontCamera = useFrontCamera, analyzer = analyzer.takeIf { it.isAvailable })
                if (analyzer.isAvailable) {
                    RecognitionOverlay(isHandDetected = handPresent)
                    HandSkeletonOverlay(landmarks, handPresent)
                }
                LsecBadge(
                    text = when {
                        showTests -> "Modo de prueba"
                        !analyzer.isAvailable -> "Reconocimiento no disponible"
                        handPresent -> "Mano detectada"
                        else -> "Buscando manos"
                    },
                    emphasis = analyzer.isAvailable && handPresent,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                )
                if (displayedGloss != null) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 8.dp).size(104.dp, 124.dp),
                        shape = LsecPanelShape,
                        border = BorderStroke(1.dp, colors.primary),
                        color = colors.surface
                    ) {
                        Hand3DViewer(
                            activeGloss = displayedGloss,
                            overlayOnMedia = true,
                            initialScale = 1.2f,
                            anchorOffset = AnchorPosition(0f, -0.26f, 0f),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            if (showTeamTools) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (trainer != null) {
                        OutlinedButton(
                            onClick = { showTraining = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            LsecIcon(R.drawable.lsec_ic_guide, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Entrenar")
                        }
                    }
                    FilterChip(
                        selected = showTests,
                        onClick = {
                            showTests = !showTests
                            previewGloss = null
                        },
                        label = { Text(if (showTests) "Pruebas activas" else "Pruebas") },
                        leadingIcon = { LsecIcon(R.drawable.lsec_ic_lab, null, Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    )
                }
                if (showTests) {
                    Text("Verificar una seña", style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LsecVocabulary.signs, key = { it.gloss }) { sign ->
                            FilterChip(
                                selected = previewGloss == sign.gloss,
                                onClick = {
                                    previewGloss = sign.gloss
                                    onSpeakResult(sign.spanish)
                                },
                                label = { Text(sign.spanish) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = LsecPanelShape,
                color = colors.surface
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (displayedLabel == null) {
                        Text(
                            when {
                                showTests -> "Selecciona una seña para probar el avatar y la voz."
                                !analyzer.isAvailable -> "Este dispositivo no pudo iniciar el detector de manos."
                                handPresent -> "Mantén la seña dentro del encuadre."
                                else -> "Coloca tus manos frente a la cámara."
                            }
                        )
                    } else {
                        Text(
                            when {
                                showTests -> "Seña de prueba"
                                handPresent -> "Seña detectada"
                                else -> "Última seña"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant
                        )
                        Text(displayedLabel, style = MaterialTheme.typography.headlineLarge,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        if (handPresent && !showTests) ConfidenceBadge(confidence)
                    }
                    Button(
                        onClick = { displayedLabel?.let(onSpeakResult) },
                        enabled = displayedLabel != null,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        LsecIcon(R.drawable.lsec_ic_speaker, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Leer en voz alta")
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }

    if (trainer != null && showTeamTools && showTraining) {
        LsecTrainingStudioSheet(trainer, handPresent, isTrackingAvailable = analyzer.isAvailable) {
            trainer.resetState()
            showTraining = false
        }
    }
}
