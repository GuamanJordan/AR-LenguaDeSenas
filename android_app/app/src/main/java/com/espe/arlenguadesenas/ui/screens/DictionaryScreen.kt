package com.espe.arlenguadesenas.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.espe.arlenguadesenas.ar.Hand3DViewer
import com.espe.arlenguadesenas.domain.model.LsecSign
import com.espe.arlenguadesenas.domain.model.LsecVocabulary

/**
 * Diccionario de las señas del MVP (LSEC). Se puede buscar y, al tocar una seña,
 * verla en 3D, repetirla y escucharla.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(
    onBack: () -> Unit,
    onSpeak: (String) -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<LsecSign?>(null) }

    val filtered = remember(query) {
        val q = LsecVocabulary.normalize(query)
        if (q.isEmpty()) {
            LsecVocabulary.signs
        } else {
            LsecVocabulary.signs.filter {
                LsecVocabulary.normalize(it.spanish).contains(q) ||
                    LsecVocabulary.normalize(it.gloss).contains(q) ||
                    LsecVocabulary.normalize(it.category).contains(q)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diccionario LSEC") },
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
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                singleLine = true,
                label = { Text("Buscar una seña") }
            )

            if (filtered.isEmpty()) {
                Text(
                    text = "No hay señas con ese nombre.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filtered) { sign ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clickable { selected = sign }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = sign.spanish, style = MaterialTheme.typography.titleLarge)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(text = sign.category, style = MaterialTheme.typography.bodyMedium)
                            }
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = "Ver la seña ${sign.spanish}"
                            )
                        }
                    }
                }
            }
        }
    }

    selected?.let { sign ->
        SignDetailDialog(
            sign = sign,
            onSpeak = onSpeak,
            onDismiss = { selected = null }
        )
    }
}

@Composable
private fun SignDetailDialog(
    sign: LsecSign,
    onSpeak: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var replayKey by remember { mutableStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sign.spanish) },
        text = {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                ) {
                    Hand3DViewer(
                        activeGloss = sign.gloss,
                        isPlaying = true,
                        speed = 1.0f,
                        repeatTrigger = replayKey,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = sign.category, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { replayKey++ }) { Text("Repetir") }
                    TextButton(onClick = { onSpeak(sign.spanish) }) { Text("Escuchar") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}
