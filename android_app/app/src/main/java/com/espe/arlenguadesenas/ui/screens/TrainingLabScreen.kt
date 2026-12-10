package com.espe.arlenguadesenas.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.espe.arlenguadesenas.R
import com.espe.arlenguadesenas.ui.components.CameraPreview
import com.espe.arlenguadesenas.ui.components.LsecBadge
import com.espe.arlenguadesenas.ui.components.LsecIcon
import com.espe.arlenguadesenas.ui.components.LsecPanelShape
import com.espe.arlenguadesenas.ui.components.LsecTopBar
import com.espe.arlenguadesenas.ui.components.RecognitionOverlay
import com.espe.arlenguadesenas.vision.CalibrationState
import com.espe.arlenguadesenas.vision.EvaluationReport
import com.espe.arlenguadesenas.vision.HandLandmarkerHelper
import com.espe.arlenguadesenas.vision.LsecSignGuide
import com.espe.arlenguadesenas.vision.LsecTelemetry
import com.espe.arlenguadesenas.vision.LsecTrainingManager
import com.espe.arlenguadesenas.vision.LsecTrainingPipeline
import com.espe.arlenguadesenas.vision.TrainingJobState
import com.espe.arlenguadesenas.vision.TrainingPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import kotlin.math.roundToInt

private const val TARGET = LsecTrainingPipeline.TARGET_RECORDINGS_PER_SIGN
private const val MIN_RECORDINGS = LsecTrainingPipeline.MIN_RECORDINGS_PER_SIGN
private const val GOAL_ACCURACY = 0.85f
private const val GOAL_LATENCY_MS = 150

/**
 * Laboratorio de entrenamiento (fase de pruebas): grabar las señas, entrenar la red con
 * todas las grabaciones a la vez y ver la precisión por seña, las confusiones y la latencia.
 */
@Composable
fun TrainingLabScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var handPresent by remember { mutableStateOf(false) }

    val analyzer = remember(context) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        HandLandmarkerHelper(context, isFrontCamera = true) { points, _, _, _ ->
            mainExecutor.execute { handPresent = points.any { it != 0f } }
        }
    }
    val trainer = remember(context, analyzer) {
        LsecTrainingManager(context, analyzer.neuralClassifier).also { analyzer.trainingManager = it }
    }
    LaunchedEffect(useFrontCamera) { analyzer.isFrontCamera = useFrontCamera }
    DisposableEffect(Unit) {
        LsecTelemetry.frameLatency.reset()
        onDispose { analyzer.trainingManager = null }
    }

    Scaffold(topBar = { LsecTopBar("Laboratorio de entrenamiento", onBack) }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LsecBadge("Experimental · fase de pruebas", emphasis = true)
                LsecBadge(if (trainer.isUsingTrainedModel) "Modelo entrenado" else "Modelo de fábrica")
            }
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                listOf("1. Grabar", "2. Entrenar", "3. Resultados").forEachIndexed { index, title ->
                    Tab(selected = tab == index, onClick = { tab = index }, text = { Text(title) })
                }
            }
            when (tab) {
                0 -> RecordTab(trainer, analyzer, handPresent, useFrontCamera) { useFrontCamera = !useFrontCamera }
                1 -> TrainTab(trainer, onShowResults = { tab = 2 })
                else -> ResultsTab(trainer)
            }
        }
    }
}

@Composable
private fun RecordTab(
    trainer: LsecTrainingManager,
    analyzer: HandLandmarkerHelper,
    handPresent: Boolean,
    useFrontCamera: Boolean,
    onSwitchCamera: () -> Unit
) {
    val context = LocalContext.current
    val selected by trainer.selectedSign.collectAsState()
    val state by trainer.state.collectAsState()
    val counts by trainer.recordingCounts.collectAsState()
    var notice by remember { mutableStateOf<String?>(null) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPermission = it
    }

    LaunchedEffect(state) {
        val current = state
        if (current is CalibrationState.Countdown) {
            delay(1000)
            trainer.updateCountdown(current.secondsLeft - 1)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val doneSigns = trainer.catalog.count { (counts[it.name] ?: 0) >= TARGET }
        Text(
            "Graba cada seña $TARGET veces. Llevas $doneSigns de ${trainer.catalog.size} señas completas.",
            style = MaterialTheme.typography.bodyMedium
        )

        if (!hasCameraPermission) {
            Button(
                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) {
                LsecIcon(R.drawable.lsec_ic_camera, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Permitir cámara para grabar")
            }
        } else {
            Box(Modifier.fillMaxWidth().height(260.dp).clip(LsecPanelShape)) {
                CameraPreview(useFrontCamera = useFrontCamera, analyzer = analyzer.takeIf { it.isAvailable })
                if (analyzer.isAvailable) RecognitionOverlay(isHandDetected = handPresent)
                OutlinedButton(
                    onClick = onSwitchCamera,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.background)
                ) {
                    LsecIcon(R.drawable.lsec_ic_camera_switch, "Cambiar cámara", Modifier.size(18.dp))
                }
            }
        }

        RecordingPanel(
            trainer = trainer,
            selected = selected,
            state = state,
            count = counts[selected.name] ?: 0,
            handPresent = handPresent,
            trackingAvailable = analyzer.isAvailable && hasCameraPermission,
            notice = notice,
            onNotice = { notice = it }
        )

        Text("Señas", style = MaterialTheme.typography.titleMedium)
        val recordingBusy = state !is CalibrationState.Idle
        trainer.catalog.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { guide ->
                    SignProgressCard(
                        guide = guide,
                        count = counts[guide.name] ?: 0,
                        selected = guide == selected,
                        enabled = !recordingBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        notice = null
                        trainer.selectSign(guide)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RecordingPanel(
    trainer: LsecTrainingManager,
    selected: LsecSignGuide,
    state: CalibrationState,
    count: Int,
    handPresent: Boolean,
    trackingAvailable: Boolean,
    notice: String?,
    onNotice: (String?) -> Unit
) {
    Surface(Modifier.fillMaxWidth(), shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (state) {
                is CalibrationState.Idle -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(selected.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        LsecBadge("$count de $TARGET", emphasis = count >= TARGET)
                    }
                    Text(selected.description, style = MaterialTheme.typography.bodyMedium)
                    selected.steps.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    LsecBadge(if (selected.isBimanual) "Usa las 2 manos" else "Usa 1 mano")
                    if (!trackingAvailable) {
                        Text("Este dispositivo no pudo iniciar el detector de manos.", color = MaterialTheme.colorScheme.error)
                    } else {
                        LsecBadge(
                            if (handPresent) "Mano detectada" else "Coloca la mano frente a la cámara",
                            emphasis = handPresent
                        )
                    }
                    Button(
                        onClick = { onNotice(null); trainer.startCountdown() },
                        enabled = trackingAvailable && handPresent,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        LsecIcon(R.drawable.lsec_ic_timer, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Grabar 5 segundos")
                    }
                }
                is CalibrationState.Countdown -> {
                    Text("Prepárate: ${selected.name}", style = MaterialTheme.typography.titleLarge)
                    Text(state.secondsLeft.toString(), style = MaterialTheme.typography.displayMedium)
                    Text("Coloca la mano en la posición inicial.")
                }
                is CalibrationState.Recording -> {
                    val time = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                    Text("Grabando ${selected.name}", style = MaterialTheme.typography.titleLarge)
                    Text(time.format(state.secondsLeft) + " s", style = MaterialTheme.typography.displayMedium)
                    LinearProgressIndicator(
                        progress = { (1 - state.secondsLeft / 5f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${state.sampleCount} cuadros con mano detectada")
                }
                is CalibrationState.Completed -> {
                    val enough = state.capturedCount >= LsecTrainingManager.MIN_FRAMES_PER_RECORDING
                    Text("Grabación terminada", style = MaterialTheme.typography.titleLarge)
                    LsecBadge("${state.capturedCount} cuadros · ${state.signName}", emphasis = enough)
                    if (!enough) {
                        Text(
                            "Muy pocos cuadros con la mano detectada. Vuelve a grabar con la mano dentro del encuadre.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Button(
                        onClick = { onNotice(trainer.saveRecording()) },
                        enabled = enough,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        LsecIcon(R.drawable.lsec_ic_check, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Guardar grabación")
                    }
                    OutlinedButton(
                        onClick = { trainer.discardRecording() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        LsecIcon(R.drawable.lsec_ic_close, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Descartar")
                    }
                }
            }
            notice?.let {
                Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }
}

@Composable
private fun SignProgressCard(
    guide: LsecSignGuide,
    count: Int,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val complete = count >= TARGET
    Surface(
        modifier = modifier.heightIn(min = 64.dp).clip(LsecPanelShape).clickable(enabled = enabled, onClick = onClick),
        shape = LsecPanelShape,
        color = if (selected) colors.primaryContainer else colors.surface,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, colors.primary) else null
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(guide.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
                if (complete) LsecIcon(R.drawable.lsec_ic_check, "Completa", Modifier.size(18.dp), tint = colors.tertiary)
            }
            LinearProgressIndicator(
                progress = { (count.toFloat() / TARGET).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
            Text("$count de $TARGET", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun TrainTab(trainer: LsecTrainingManager, onShowResults: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val counts by trainer.recordingCounts.collectAsState()
    val job by trainer.trainingState.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val running = job is TrainingJobState.Running

    val total = counts.values.sum()
    val ready = trainer.catalog.filter { (counts[it.name] ?: 0) >= MIN_RECORDINGS }
    val missing = trainer.catalog.filter { (counts[it.name] ?: 0) < MIN_RECORDINGS }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(Modifier.fillMaxWidth(), shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Datos guardados", style = MaterialTheme.typography.titleLarge)
                Text("$total grabaciones en ${counts.count { it.value > 0 }} señas.")
                Text(
                    "Entran al entrenamiento las señas con al menos $MIN_RECORDINGS grabaciones: ${ready.size} de ${trainer.catalog.size}.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (missing.isNotEmpty()) {
                    Text(
                        "Faltan datos de: " + missing.joinToString(", ") { it.name } +
                            ". La app no podrá reconocer estas señas con el modelo entrenado.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Surface(Modifier.fillMaxWidth(), shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Entrenar", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Se entrena una red nueva con las grabaciones de todas las señas a la vez. " +
                        "Antes se separa una parte de las grabaciones para medir la precisión con datos que la red no ha visto.",
                    style = MaterialTheme.typography.bodyMedium
                )
                when (val current = job) {
                    is TrainingJobState.Running -> {
                        Text(
                            when (current.phase) {
                                TrainingPhase.LOADING -> "Leyendo grabaciones…"
                                TrainingPhase.EVALUATING -> "Midiendo la precisión…"
                                TrainingPhase.TRAINING_FINAL -> "Entrenando el modelo final…"
                            },
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        LinearProgressIndicator(progress = { current.percent / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("${current.percent} %", style = MaterialTheme.typography.labelMedium)
                    }
                    is TrainingJobState.Done -> {
                        LsecBadge("Entrenamiento listo: el reconocimiento ya usa el modelo nuevo", emphasis = true)
                        current.report.recordingAccuracy?.let {
                            Text("Precisión medida: ${percent(it)}", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(onClick = onShowResults, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("Ver resultados")
                        }
                    }
                    is TrainingJobState.Failed -> Text("No se pudo entrenar: ${current.message}", color = MaterialTheme.colorScheme.error)
                    TrainingJobState.Idle -> Unit
                }
                Button(
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.Default) {
                                trainer.trainWithAllRecordings { coroutineContext.ensureActive() }
                            }
                        }
                    },
                    enabled = !running && trainer.canTrain(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    LsecIcon(R.drawable.lsec_ic_lab, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Entrenar con todas las señas")
                }
                if (!trainer.canTrain()) {
                    Text(
                        "Graba al menos $MIN_RECORDINGS veces dos señas o más para poder entrenar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (running) Text("No cierres esta pantalla hasta que termine.", style = MaterialTheme.typography.bodyMedium)
            }
        }

        Surface(Modifier.fillMaxWidth(), shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Datos y modelo", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(
                    onClick = { shareExport(context, trainer) },
                    enabled = total > 0 && !running,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Exportar grabaciones e informe") }
                OutlinedButton(
                    onClick = { confirmReset = true },
                    enabled = trainer.isUsingTrainedModel && !running,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    LsecIcon(R.drawable.lsec_ic_repeat, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Volver al modelo original")
                }
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = total > 0 && !running,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Borrar todas las grabaciones", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Borrar todas las grabaciones?") },
            text = { Text("Se borrarán las $total grabaciones de este teléfono. No se puede deshacer. El modelo entrenado se conserva.") },
            confirmButton = {
                TextButton(onClick = { trainer.deleteAllRecordings(); confirmDelete = false }) {
                    Text("Borrar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } }
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("¿Volver al modelo original?") },
            text = { Text("El reconocimiento usará otra vez el modelo de fábrica. Las grabaciones se conservan y puedes volver a entrenar.") },
            confirmButton = {
                TextButton(onClick = { trainer.resetToFactoryModel(); confirmReset = false }) { Text("Volver al original") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun ResultsTab(trainer: LsecTrainingManager) {
    val context = LocalContext.current
    val report by trainer.lastReport.collectAsState()
    var latency by remember { mutableStateOf(LsecTelemetry.frameLatency.stats()) }
    LaunchedEffect(Unit) {
        while (true) {
            latency = LsecTelemetry.frameLatency.stats()
            delay(1000)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val current = report
        if (current == null) {
            Surface(Modifier.fillMaxWidth(), shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Aún no hay resultados", style = MaterialTheme.typography.titleLarge)
                    Text("Graba las señas y entrena en la pestaña 2 para medir la precisión.")
                }
            }
        } else {
            AccuracySummary(current)
            PerSignResults(current)
            ConfusionList(current)
        }

        Surface(Modifier.fillMaxWidth(), shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Latencia por cuadro", style = MaterialTheme.typography.titleLarge)
                val stats = latency
                if (stats == null) {
                    Text("Se mide mientras la cámara detecta una mano. Abre la pestaña 1 y coloca la mano frente a la cámara.")
                } else {
                    Text("Promedio: ${stats.averageMs.roundToInt()} ms · p95: ${stats.p95Ms} ms", style = MaterialTheme.typography.titleMedium)
                    LsecBadge(
                        if (stats.p95Ms <= GOAL_LATENCY_MS) "Cumple la meta de $GOAL_LATENCY_MS ms" else "Por encima de la meta de $GOAL_LATENCY_MS ms",
                        emphasis = stats.p95Ms <= GOAL_LATENCY_MS
                    )
                    Text(
                        "Medido en ${stats.frames} cuadros de esta sesión (detección de la mano más clasificación).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (current != null) {
            OutlinedButton(
                onClick = { shareExport(context, trainer) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) { Text("Exportar grabaciones e informe") }
        }
    }
}

@Composable
private fun AccuracySummary(report: EvaluationReport) {
    Surface(Modifier.fillMaxWidth(), shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Precisión", style = MaterialTheme.typography.titleLarge)
            val acc = report.recordingAccuracy
            if (acc == null) {
                Text("No hubo grabaciones de prueba. Graba al menos $MIN_RECORDINGS veces cada seña.")
            } else {
                Text(percent(acc), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                Text("de las grabaciones de prueba reconocidas correctamente (${report.testRecordings} grabaciones).")
                LsecBadge(
                    if (acc >= GOAL_ACCURACY) "Cumple la meta de 85 %" else "Por debajo de la meta de 85 %",
                    emphasis = acc >= GOAL_ACCURACY
                )
                report.frameAccuracy?.let {
                    Text(
                        "Cuadro por cuadro: ${percent(it)} de ${report.testFrames} cuadros.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                "Entrenado con ${report.trainRecordings} grabaciones (${report.trainFrames} cuadros).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PerSignResults(report: EvaluationReport) {
    Surface(Modifier.fillMaxWidth(), shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Por seña", style = MaterialTheme.typography.titleLarge)
            report.perClass.forEach { result ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row {
                        Text(result.gloss, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Text(
                            result.accuracy?.let { "${percent(it)} (${result.correctRecordings}/${result.testRecordings})" } ?: "Sin datos de prueba",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    LinearProgressIndicator(
                        progress = { result.accuracy ?: 0f },
                        modifier = Modifier.fillMaxWidth(),
                        color = if ((result.accuracy ?: 0f) >= GOAL_ACCURACY) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfusionList(report: EvaluationReport) {
    val confusions = report.topConfusions()
    Surface(Modifier.fillMaxWidth(), shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Confusiones frecuentes", style = MaterialTheme.typography.titleLarge)
            if (confusions.isEmpty()) {
                Text("Ninguna seña se confundió con otra en más del 10 % de sus cuadros.")
            } else {
                confusions.forEach {
                    Text("${it.actual} se confunde con ${it.predicted}: ${percent(it.share)} de sus cuadros")
                }
                Text(
                    "Las señas que se distinguen por el movimiento (por ejemplo HOLA y CHAO) pueden confundirse, " +
                        "porque el clasificador mira un cuadro a la vez.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun percent(value: Float): String = "${(value * 100).roundToInt()} %"

/** Comparte el CSV de grabaciones y el informe (WhatsApp, correo, Drive…). */
private fun shareExport(context: Context, trainer: LsecTrainingManager) {
    val dir = File(context.cacheDir, "exports")
    val files = trainer.exportTo(dir)
    val uris = ArrayList<Uri>(files.map { FileProvider.getUriForFile(context, context.packageName + ".fileprovider", it) })
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "text/plain"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        putExtra(Intent.EXTRA_SUBJECT, "LSEC Comunica: datos de entrenamiento")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Exportar datos de entrenamiento"))
}
