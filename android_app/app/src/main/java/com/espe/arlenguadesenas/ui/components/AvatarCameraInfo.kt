package com.espe.arlenguadesenas.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.espe.arlenguadesenas.ar.AvatarCameraSupport
import com.espe.arlenguadesenas.ar.checkAvatarCameraSupport

@Composable
fun rememberAvatarCameraSupport(): State<AvatarCameraSupport> {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val support = remember(context) { mutableStateOf(checkAvatarCameraSupport(context)) }
    DisposableEffect(context, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) support.value = checkAvatarCameraSupport(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return support
}

@Composable
fun AvatarCameraInfo(
    support: AvatarCameraSupport,
    onDismiss: () -> Unit,
    onOpen: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = LsecPanelShape,
        title = { Text("Avatar sobre la cámara") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LsecBadge(support.label, emphasis = support == AvatarCameraSupport.Ready)
                Text(support.explanation)
                Text("Toca el video para mover el avatar dentro del encuadre. Su posición se mantiene en la pantalla al mover el celular.")
            }
        },
        confirmButton = {
            TextButton(
                onClick = if (support.canOpen) onOpen else onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(when (support) {
                    AvatarCameraSupport.Ready -> "Abrir cámara"
                    AvatarCameraSupport.NeedsPermission -> "Dar permiso"
                    AvatarCameraSupport.Unknown -> "Intentar abrir"
                    else -> "Entendido"
                })
            }
        },
        dismissButton = {
            if (support.canOpen) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cerrar") }
            }
        }
    )
}
