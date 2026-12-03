package com.espe.arlenguadesenas.ar

import android.content.Context
import com.google.ar.core.ArCoreApk

class ArSceneManager(private val context: Context) {
    val planeHelper = PlaneAnchorHelper(context)
    val avatarController = Avatar3DController()
    var isSessionActive = false
        private set
    var currentAnchor: AnchorPosition = planeHelper.defaultAnchor()
        private set

    fun isArCoreSupported(): Boolean {
        return try {
            val availability = ArCoreApk.getInstance().checkAvailability(context)
            availability.isSupported
        } catch (_: Throwable) {
            false
        }
    }

    fun startSession() {
        isSessionActive = true
    }

    fun placeAnchorAt(screenX: Float, screenY: Float, viewWidth: Int, viewHeight: Int): AnchorPosition {
        currentAnchor = planeHelper.calculateAnchorCoordinates(screenX, screenY, viewWidth, viewHeight)
        return currentAnchor
    }

    fun resetAnchor(): AnchorPosition {
        currentAnchor = planeHelper.defaultAnchor()
        return currentAnchor
    }

    fun stopSession() {
        isSessionActive = false
        avatarController.resetToIdle()
    }
}
