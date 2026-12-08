package com.espe.arlenguadesenas.ar

import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/**
 * Componente Jetpack Compose que encapsula la vista OpenGL ES 3.0 del avatar 3D detallado LSEC.
 * Gestiona el ciclo de vida de GLSurfaceView, soporta fondo transparente para modo RA
 * sobre cámara, rotación orbital 360°, zoom táctil y reposicionamiento por toque.
 */
@Composable
fun Hand3DViewer(
    activeGloss: String,
    isPlaying: Boolean = true,
    speed: Float = 1.0f,
    transparentBackground: Boolean = false,
    overlayOnMedia: Boolean = transparentBackground,
    initialScale: Float = 1.0f,
    repeatTrigger: Int = 0,
    anchorOffset: AnchorPosition = AnchorPosition(0f, -0.22f, 0f),
    onAnchorTap: ((Float, Float, Int, Int) -> Unit)? = null,
    onFirstFrame: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current.applicationContext
    val firstFrameCallback by rememberUpdatedState(onFirstFrame)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    // La superficie con alfa también puede dibujar un fondo opaco en Estudio.
    val renderer = remember(context, overlayOnMedia) {
        Hand3DRenderer(context, transparentBackground) {
            mainHandler.post { firstFrameCallback() }
        }
    }
    SideEffect { renderer.clearToTransparent = transparentBackground }
    val lifecycleOwner = LocalLifecycleOwner.current
    var glSurfaceViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    // Actualizar parámetros reactivos del renderizador
    LaunchedEffect(activeGloss, renderer) {
        renderer.activeGloss = activeGloss
        // En una secuencia, cada seña nueva empieza su animación desde el principio
        renderer.resetAnimation()
    }
    LaunchedEffect(isPlaying, renderer) {
        renderer.isPlaying = isPlaying
    }
    LaunchedEffect(speed, renderer) {
        renderer.playbackSpeed = speed
    }
    LaunchedEffect(initialScale, renderer) {
        renderer.scale = initialScale
    }
    LaunchedEffect(repeatTrigger, renderer) {
        if (repeatTrigger > 0) {
            renderer.resetAnimation()
        }
    }
    LaunchedEffect(anchorOffset, renderer) {
        renderer.anchorX = anchorOffset.x
        renderer.anchorY = anchorOffset.y
        renderer.anchorZ = anchorOffset.z
    }

    // Sincronizar onResume / onPause de GLSurfaceView con el ciclo de vida Android
    DisposableEffect(lifecycleOwner, glSurfaceViewRef) {
        val view = glSurfaceViewRef
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            view?.onPause()
        }
    }

    var rotX by remember { mutableStateOf(4f) }
    var rotY by remember { mutableStateOf(0f) }
    var zoomScale by remember(initialScale) { mutableStateOf(initialScale) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(renderer) {
                // Control táctil de rotación 360° (arrastre con 1 dedo)
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    rotY += dragAmount.x * 0.45f
                    rotX = (rotX + dragAmount.y * 0.45f).coerceIn(-85f, 85f)

                    renderer.rotationY = rotY
                    renderer.rotationX = rotX
                }
            }
            .pointerInput(renderer) {
                // Control táctil de zoom con pellizco (pinch to zoom)
                detectTransformGestures { _, _, zoom, _ ->
                    zoomScale = (zoomScale * zoom).coerceIn(0.6f, 2.5f)
                    renderer.scale = zoomScale
                }
            }
            .let { baseModifier ->
                if (onAnchorTap != null) {
                    baseModifier.pointerInput(onAnchorTap) {
                        detectTapGestures { offset ->
                            onAnchorTap(offset.x, offset.y, size.width, size.height)
                        }
                    }
                } else {
                    baseModifier
                }
            }
    ) {
        key(renderer) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(3)
                        if (overlayOnMedia) {
                            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                            holder.setFormat(PixelFormat.TRANSLUCENT)
                        }
                        if (overlayOnMedia) {
                            setZOrderMediaOverlay(true)
                        }
                        clipToOutline = true
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                        glSurfaceViewRef = this
                    }
                }
            )
        }
    }
}

