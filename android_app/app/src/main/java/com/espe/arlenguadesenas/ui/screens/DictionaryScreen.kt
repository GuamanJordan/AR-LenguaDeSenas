package com.espe.arlenguadesenas.ui.screens

import com.espe.arlenguadesenas.ui.components.LsecIcon
import com.espe.arlenguadesenas.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.espe.arlenguadesenas.ar.Hand3DViewer
import com.espe.arlenguadesenas.ar.AnchorPosition
import com.espe.arlenguadesenas.domain.model.LsecSign
import com.espe.arlenguadesenas.domain.model.LsecVocabulary
import com.espe.arlenguadesenas.ui.components.LsecBadge
import com.espe.arlenguadesenas.ui.components.LsecPanelShape
import com.espe.arlenguadesenas.ui.components.LsecTopBar

@Composable
fun DictionaryScreen(onBack: () -> Unit, onSpeak: (String) -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<LsecSign?>(null) }

    val filtered = remember(query) {
        val normalized = LsecVocabulary.normalize(query)
        LsecVocabulary.signs.filter { sign ->
            listOf(sign.spanish, sign.gloss, sign.category).any {
                LsecVocabulary.normalize(it).contains(normalized)
            }
        }
    }

    Scaffold(topBar = { LsecTopBar("Diccionario", onBack) }) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Busca una palabra y consulta su seña en LSEC.", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Buscar una seña") },
                leadingIcon = { LsecIcon(R.drawable.lsec_ic_search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            LsecIcon(R.drawable.lsec_ic_close, contentDescription = "Borrar búsqueda")
                        }
                    }
                },
                singleLine = true,
                shape = LsecPanelShape
            )

            if (filtered.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LsecIcon(R.drawable.lsec_ic_search, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("No hay señas con ese nombre.", textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.gloss }) { sign ->
                        Surface(
                            onClick = { selected = sign },
                            modifier = Modifier.fillMaxWidth(),
                            shape = LsecPanelShape,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(sign.spanish, style = MaterialTheme.typography.titleMedium)
                                    LsecBadge(sign.category)
                                }
                                LsecIcon(R.drawable.lsec_ic_next, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { SignDetailDialog(it, onSpeak) { selected = null } }
}

@Composable
private fun SignDetailDialog(sign: LsecSign, onSpeak: (String) -> Unit, onDismiss: () -> Unit) {
    var replayKey by remember { mutableIntStateOf(0) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = LsecPanelShape, color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(sign.spanish, style = MaterialTheme.typography.headlineLarge)
                LsecBadge(sign.category)
                Hand3DViewer(
                    activeGloss = sign.gloss,
                    repeatTrigger = replayKey,
                    initialScale = 1.42f,
                    anchorOffset = AnchorPosition(0f, -0.27f, 0f),
                    modifier = Modifier.fillMaxWidth().height(230.dp).clip(LsecPanelShape)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { replayKey++ },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        LsecIcon(R.drawable.lsec_ic_repeat, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Repetir")
                    }
                    FilledTonalButton(
                        onClick = { onSpeak(sign.spanish) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        LsecIcon(R.drawable.lsec_ic_speaker, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Escuchar")
                    }
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Cerrar")
                }
            }
        }
    }
}
