package com.espe.arlenguadesenas.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.espe.arlenguadesenas.ar.ArSceneManager
import com.espe.arlenguadesenas.ar.AnchorPosition
import com.espe.arlenguadesenas.ar.Hand3DViewer

/**
 * Contenedor de Realidad Aumentada y Visualizador 3D interactivo.
 * En modo RA con cámara activa, proyecta el avatar humano 3D con fondo transparente sobre CameraPreview
 * y permite moverlo por toque dentro del encuadre; si no hay cámara/RA, usa el modo estudio 3D.
 */
@Composable
fun ArViewContainer(
    activeGloss: String,
    isPlaying: Boolean = true,
    speed: Float = 1.0f,
    repeatTrigger: Int = 0,
    isArModeEnabled: Boolean = true,
    hasCameraPermission: Boolean = false,
    onAvatarFirstFrame: () -> Unit,
    onCameraStreaming: (Boolean) -> Unit,
    onCameraFailure: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sceneManager = remember(context) { ArSceneManager(context) }
    var anchorOffset by remember { mutableStateOf(sceneManager.currentAnchor) }

    val showCameraBackdrop = isArModeEnabled && hasCameraPermission

    DisposableEffect(showCameraBackdrop, sceneManager) {
        if (showCameraBackdrop) {
            sceneManager.startSession()
        }
        onDispose {
            sceneManager.stopSession()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (showCameraBackdrop) {
            CameraPreview(
                useFrontCamera = false,
                useSurfaceView = true,
                onStreaming = onCameraStreaming,
                onFailure = onCameraFailure,
                modifier = Modifier.fillMaxSize()
            )
        }

        Hand3DViewer(
            activeGloss = activeGloss,
            isPlaying = isPlaying,
            speed = speed,
            transparentBackground = showCameraBackdrop,
            overlayOnMedia = true,
            onFirstFrame = onAvatarFirstFrame,
            repeatTrigger = repeatTrigger,
            initialScale = if (showCameraBackdrop) 1f else 1.42f,
            anchorOffset = if (showCameraBackdrop) anchorOffset else AnchorPosition(0f, -0.27f, 0f),
            onAnchorTap = if (showCameraBackdrop) {
                { x, y, width, height ->
                    anchorOffset = sceneManager.placeAnchorAt(x, y, width, height)
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
