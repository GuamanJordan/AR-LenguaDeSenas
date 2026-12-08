package com.espe.arlenguadesenas.ui.components

import com.espe.arlenguadesenas.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.espe.arlenguadesenas.vision.CalibrationState
import com.espe.arlenguadesenas.vision.LsecTrainingManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LsecTrainingStudioSheet(
    trainingManager: LsecTrainingManager,
    isHandDetected: Boolean,
    isTrackingAvailable: Boolean,
    onDismiss: () -> Unit
) {
    val selected by trainingManager.selectedSign.collectAsState()
    val state by trainingManager.state.collectAsState()
    val scope = rememberCoroutineScope()
    var isCalibrating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val sheetScroll = rememberScrollState()

    LaunchedEffect(state) {
        val current = state
        when (current) {
            is CalibrationState.Countdown -> {
                delay(1000)
                trainingManager.updateCountdown(current.secondsLeft - 1)
            }
            is CalibrationState.Recording -> Unit
            else -> sheetScroll.scrollTo(0)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isCalibrating) onDismiss() },
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(sheetScroll).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Entrenar señas", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                IconButton(onClick = onDismiss, enabled = !isCalibrating) {
                    LsecIcon(R.drawable.lsec_ic_close, "Cerrar entrenamiento")
                }
            }
            val current = state
            if (current is CalibrationState.Idle) {
                Text("Selecciona la seña que quieres calibrar.")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(trainingManager.catalog, key = { it.id }) { guide ->
                        FilterChip(
                            selected = guide == selected,
                            onClick = {
                                error = null
                                trainingManager.selectSign(guide)
                            },
                            label = { Text(guide.name) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
            Surface(
                Modifier.fillMaxWidth(),
                shape = LsecPanelShape,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (isCalibrating || current is CalibrationState.Training) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Calibrando…", style = MaterialTheme.typography.titleLarge)
                    } else when (current) {
                        is CalibrationState.Idle -> {
                            Text(selected.title, style = MaterialTheme.typography.titleLarge)
                            LsecBadge(if (selected.isBimanual) "2 manos" else "1 mano")
                            if (isTrackingAvailable) {
                                HandTrackingStatus(isHandDetected)
                            } else {
                                LsecBadge("Seguimiento no disponible en este dispositivo")
                            }
                            Button(
                                onClick = { trainingManager.startCountdown() },
                                enabled = isHandDetected,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Grabar 5 segundos")
                            }
                            HorizontalDivider()
                            Text(selected.description)
                            selected.steps.forEach { step -> Text(step, style = MaterialTheme.typography.bodyMedium) }
                        }
                        is CalibrationState.Countdown -> {
                            LsecIcon(R.drawable.lsec_ic_timer, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Prepárate", style = MaterialTheme.typography.titleLarge)
                            Text(current.secondsLeft.toString(), style = MaterialTheme.typography.displayMedium)
                            Text("Coloca la mano en la posición inicial.")
                        }
                        is CalibrationState.Recording -> {
                            Text("Grabando " + selected.name, style = MaterialTheme.typography.titleLarge)
                            val time = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                            Text(time.format(current.secondsLeft) + " s", style = MaterialTheme.typography.displayMedium)
                            LinearProgressIndicator(
                                progress = { (1 - current.secondsLeft / 5f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(current.sampleCount.toString() + " muestras")
                            HandTrackingStatus(isHandDetected)
                        }
                        is CalibrationState.Completed -> {
                            Text("Grabación finalizada", style = MaterialTheme.typography.titleLarge)
                            LsecBadge(current.capturedCount.toString() + " muestras · " + current.signName)
                            if (current.capturedCount < 5) Text("Se necesitan al menos 5 muestras válidas. Vuelve a grabar con la mano en el encuadre.")
                            Button(
                                enabled = current.capturedCount >= 5,
                                onClick = {
                                    error = null
                                    isCalibrating = true
                                    scope.launch {
                                        val failure = withContext(Dispatchers.Default) {
                                            var message: String? = null
                                            trainingManager.trainNow { successful, result -> if (!successful) message = result }
                                            message
                                        }
                                        error = failure
                                        isCalibrating = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Calibrar")
                            }
                            OutlinedButton(
                                onClick = {
                                    error = null
                                    trainingManager.startCountdown()
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Grabar otra vez")
                            }
                        }
                        is CalibrationState.Success -> {
                            LsecIcon(R.drawable.lsec_ic_check, null, tint = MaterialTheme.colorScheme.tertiary)
                            Text("Calibración lista", style = MaterialTheme.typography.titleLarge)
                            Text(current.message)
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Probar reconocimiento", textAlign = TextAlign.Center)
                            }
                            OutlinedButton(
                                onClick = { trainingManager.resetState() },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Calibrar otra seña")
                            }
                        }
                        is CalibrationState.Training -> Unit
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun HandTrackingStatus(isHandDetected: Boolean) {
    LsecBadge(
        text = if (isHandDetected) "Mano detectada" else "Coloca la mano frente a la cámara",
        emphasis = isHandDetected
    )
}
