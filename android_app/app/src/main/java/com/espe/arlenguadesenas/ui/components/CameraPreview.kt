package com.espe.arlenguadesenas.ui.components

import android.util.Log
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import java.util.concurrent.Executors

@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    useFrontCamera: Boolean = false,
    analyzer: ImageAnalysis.Analyzer? = null,
    useSurfaceView: Boolean = false,
    onStreaming: ((Boolean) -> Unit)? = null,
    onFailure: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val streamingCallback by rememberUpdatedState(onStreaming)
    val failureCallback by rememberUpdatedState(onFailure)

    DisposableEffect(useFrontCamera, previewViewRef, lifecycleOwner, analyzer) {
        val view = previewViewRef ?: return@DisposableEffect onDispose {}
        val openedAt = SystemClock.elapsedRealtime()
        var loggedFirstStream = false
        val future = ProcessCameraProvider.getInstance(context)
        val executor = analyzer?.let { Executors.newSingleThreadExecutor() }
        var disposed = false
        var provider: ProcessCameraProvider? = null
        var useCases = emptyArray<UseCase>()
        var cameraState: LiveData<CameraState>? = null
        val errorObserver = Observer<CameraState> { state ->
            val explanation = when (state.error?.code) {
                CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE ->
                    "Otra aplicación está usando la cámara. Ciérrala y vuelve a intentar."
                CameraState.ERROR_CAMERA_DISABLED ->
                    "Android tiene bloqueada la cámara. Revisa los controles de privacidad del sistema."
                CameraState.ERROR_STREAM_CONFIG, CameraState.ERROR_CAMERA_FATAL_ERROR ->
                    "Android no pudo activar el video de la cámara trasera."
                else -> null
            }
            if (explanation != null) failureCallback?.invoke(explanation)
        }
        val streamObserver = Observer<PreviewView.StreamState> { state ->
            val streaming = state == PreviewView.StreamState.STREAMING
            if (streaming && !loggedFirstStream) {
                loggedFirstStream = true
                Log.d("LsecAvatarTiming", "camera_stream ms=${SystemClock.elapsedRealtime() - openedAt}")
            }
            streamingCallback?.invoke(streaming)
        }
        if (onStreaming != null) view.previewStreamState.observe(lifecycleOwner, streamObserver)

        future.addListener({
            if (!disposed) {
                try {
                    val cameraProvider = future.get()
                    val preview = Preview.Builder().build().apply { setSurfaceProvider(view.surfaceProvider) }
                    val analysis = if (analyzer != null && executor != null) {
                        ImageAnalysis.Builder()
                            .setTargetResolution(Size(480, 640))
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .build()
                            .apply { setAnalyzer(executor, analyzer) }
                    } else {
                        null
                    }
                    val camera = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    provider = cameraProvider
                    useCases = listOfNotNull(preview, analysis).toTypedArray()
                    val boundCamera = cameraProvider.bindToLifecycle(lifecycleOwner, camera, *useCases)
                    if (onFailure != null) {
                        cameraState = boundCamera.cameraInfo.cameraState
                        cameraState?.observe(lifecycleOwner, errorObserver)
                    }
                } catch (error: Exception) {
                    Log.e("CameraPreview", "No se pudo abrir la cámara", error)
                    failureCallback?.invoke("No se pudo abrir la cámara trasera. Revisa el permiso y el acceso a la cámara en Android.")
                }
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
            cameraState?.removeObserver(errorObserver)
            view.previewStreamState.removeObserver(streamObserver)
            provider?.unbind(*useCases)
            executor?.shutdown()
        }
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                // Un avatar OpenGL superpuesto necesita la cámara en una superficie independiente.
                implementationMode = if (useSurfaceView) {
                    PreviewView.ImplementationMode.PERFORMANCE
                } else {
                    PreviewView.ImplementationMode.COMPATIBLE
                }
                previewViewRef = this
            }
        }
    )
}
