package com.espe.arlenguadesenas.ar

import android.content.Context

data class AnchorPosition(val x: Float, val y: Float, val z: Float)

class PlaneAnchorHelper(private val context: Context? = null) {
    var isPlaneDetected = false
        private set

    fun onPlaneDetectedNotification() {
        isPlaneDetected = true
    }

    /**
     * Proyecta coordenadas táctiles de pantalla hacia el espacio 3D del renderizador
     * para anclar o reubicar el modelo sobre la vista de cámara en modo RA.
     */
    fun calculateAnchorCoordinates(
        screenX: Float,
        screenY: Float,
        viewWidth: Int = 1080,
        viewHeight: Int = 1920
    ): AnchorPosition {
        val safeWidth = viewWidth.coerceAtLeast(1).toFloat()
        val safeHeight = viewHeight.coerceAtLeast(1).toFloat()

        val normX = ((screenX / safeWidth) * 2f - 1f).coerceIn(-1f, 1f)
        val normY = (1f - (screenY / safeHeight) * 2f).coerceIn(-1f, 1f)

        val worldX = (normX * 0.75f).coerceIn(-0.75f, 0.75f)
        val worldY = (normY * 0.55f - 0.10f).coerceIn(-0.65f, 0.45f)
        isPlaneDetected = true
        return AnchorPosition(worldX, worldY, 0f)
    }

    fun defaultAnchor(): AnchorPosition = AnchorPosition(0f, -0.22f, 0f)
}
