package com.espe.arlenguadesenas.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.espe.arlenguadesenas.ui.SettingsStore

/** Ajustes de accesibilidad. Cada interruptor se guarda y cambia el comportamiento de la app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    store: SettingsStore,
    onBack: () -> Unit
) {
    var haptic by remember { mutableStateOf(store.hapticEnabled) }
    var autoSpeak by remember { mutableStateOf(store.autoSpeak) }
    var teamTools by remember { mutableStateOf(store.teamToolsEnabled) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Regresar al menú principal"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            SettingRow(
                title = "Vibración al detectar",
                description = "Un aviso táctil cuando se reconoce una seña, sin depender del sonido.",
                checked = haptic,
                onChange = { haptic = it; store.hapticEnabled = it }
            )
            SettingRow(
                title = "Leer en voz alta automáticamente",
                description = "Pronuncia cada seña reconocida, para la persona oyente.",
                checked = autoSpeak,
                onChange = { autoSpeak = it; store.autoSpeak = it }
            )
            SettingRow(
                title = "Herramientas del equipo",
                description = "Muestra los botones Entrenar y Test en la pantalla de reconocimiento.",
                checked = teamTools,
                onChange = { teamTools = it; store.teamToolsEnabled = it }
            )
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = description, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
