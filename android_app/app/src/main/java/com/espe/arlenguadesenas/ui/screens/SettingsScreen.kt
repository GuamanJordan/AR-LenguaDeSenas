package com.espe.arlenguadesenas.ui.screens

import com.espe.arlenguadesenas.ui.components.LsecIcon
import com.espe.arlenguadesenas.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.annotation.DrawableRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.espe.arlenguadesenas.ui.SettingsStore
import com.espe.arlenguadesenas.ui.components.LsecBadge
import com.espe.arlenguadesenas.ui.components.LsecPanelShape
import com.espe.arlenguadesenas.ui.components.LsecTopBar

@Composable
fun SettingsScreen(store: SettingsStore, onBack: () -> Unit, onOpenTrainingLab: () -> Unit = {}) {
    var haptic by remember { mutableStateOf(store.hapticEnabled) }
    var autoSpeak by remember { mutableStateOf(store.autoSpeak) }
    var teamTools by remember { mutableStateOf(store.teamToolsEnabled) }

    Scaffold(topBar = { LsecTopBar("Ajustes", onBack) }) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingRow("Vibración al detectar", "Avisa cuando se reconoce una seña.", R.drawable.lsec_ic_vibration, haptic) {
                haptic = it
                store.hapticEnabled = it
            }
            SettingRow("Leer automáticamente", "Pronuncia cada seña reconocida.", R.drawable.lsec_ic_speaker, autoSpeak) {
                autoSpeak = it
                store.autoSpeak = it
            }
            SettingRow("Herramientas del equipo", "Muestra Entrenar y Pruebas en la cámara de Señas a texto.", R.drawable.lsec_ic_tools, teamTools) {
                teamTools = it
                store.teamToolsEnabled = it
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fase de pruebas", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                LsecBadge("Experimental", emphasis = true)
            }
            Surface(shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpenTrainingLab).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = LsecPanelShape,
                        color = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ) {
                        LsecIcon(R.drawable.lsec_ic_lab, null, Modifier.padding(9.dp).size(20.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Laboratorio de entrenamiento", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Graba las señas, entrena el reconocimiento y mide su precisión.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LsecIcon(R.drawable.lsec_ic_next, null, Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    description: String,
    @DrawableRes icon: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Surface(shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = LsecPanelShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                LsecIcon(icon, null, Modifier.padding(9.dp).size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}
