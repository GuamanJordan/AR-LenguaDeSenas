package com.espe.arlenguadesenas.ui.components

import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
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
import java.util.concurrent.Executors

@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    useFrontCamera: Boolean = false,
    analyzer: ImageAnalysis.Analyzer? = null,
    useSurfaceView: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(useFrontCamera, previewViewRef, lifecycleOwner, analyzer) {
        val view = previewViewRef ?: return@DisposableEffect onDispose {}
        val future = ProcessCameraProvider.getInstance(context)
        val executor = analyzer?.let { Executors.newSingleThreadExecutor() }
        var disposed = false
        var provider: ProcessCameraProvider? = null
        var useCases = emptyArray<UseCase>()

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
                    cameraProvider.bindToLifecycle(lifecycleOwner, camera, *useCases)
                } catch (error: Exception) {
                    Log.e("CameraPreview", "No se pudo abrir la cámara", error)
                }
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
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
