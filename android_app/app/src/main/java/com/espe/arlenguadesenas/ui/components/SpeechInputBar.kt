package com.espe.arlenguadesenas.ui.components

import com.espe.arlenguadesenas.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

@Composable
fun SpeechInputBar(
    onSendText: (String) -> Unit,
    onStartVoice: () -> Unit,
    isListening: Boolean = false,
    modifier: Modifier = Modifier
) {
    var text by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    fun send() {
        if (text.isBlank()) return
        onSendText(text)
        text = ""
        focusManager.clearFocus()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Escribe un mensaje") },
            shape = LsecPanelShape,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() })
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onStartVoice,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                LsecIcon(if (isListening) R.drawable.lsec_ic_stop else R.drawable.lsec_ic_mic, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isListening) "Detener dictado" else "Micrófono")
            }
            Button(
                onClick = { send() },
                enabled = text.isNotBlank(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text("Traducir")
            }
        }
    }
}
