package com.espe.arlenguadesenas.ar

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.core.content.ContextCompat

enum class AvatarCameraSupport(val label: String, val explanation: String) {
    Ready("Disponible para probar", "Este equipo cumple los requisitos para abrir la cámara del avatar."),
    NeedsPermission("Falta permiso de cámara", "Activa el permiso de cámara para ver y mover el avatar sobre el video."),
    NoRearCamera("Falta cámara trasera", "Este modo necesita una cámara trasera. Puedes ver el avatar en Estudio 3D."),
    NoOpenGl("Requiere OpenGL ES 3.0", "Este equipo no admite la versión de OpenGL necesaria para mostrar el avatar 3D."),
    Disabled("Cámara bloqueada", "Revisa si el acceso a la cámara está desactivado en los controles de privacidad del sistema."),
    Unknown("Cámara no disponible", "Android no pudo consultar la cámara trasera. Vuelve a intentarlo desde Estudio 3D.");

    val canOpen: Boolean
        get() = this == Ready || this == NeedsPermission || this == Unknown
}

fun checkAvatarCameraSupport(context: Context): AvatarCameraSupport {
    val graphicsVersion = context.getSystemService(ActivityManager::class.java)
        ?.deviceConfigurationInfo?.reqGlEsVersion
    if (graphicsVersion != null && graphicsVersion < 0x00030000) {
        return AvatarCameraSupport.NoOpenGl
    }

    val manager = context.getSystemService(CameraManager::class.java)
        ?: return AvatarCameraSupport.Unknown
    val hasRearCamera = try {
        manager.cameraIdList.any { cameraId ->
            manager.getCameraCharacteristics(cameraId).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (error: CameraAccessException) {
        return if (error.reason == CameraAccessException.CAMERA_DISABLED) {
            AvatarCameraSupport.Disabled
        } else {
            AvatarCameraSupport.Unknown
        }
    } catch (_: SecurityException) {
        return AvatarCameraSupport.Unknown
    } catch (_: IllegalArgumentException) {
        return AvatarCameraSupport.Unknown
    }
    if (!hasRearCamera) return AvatarCameraSupport.NoRearCamera

    return if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    ) {
        AvatarCameraSupport.Ready
    } else {
        AvatarCameraSupport.NeedsPermission
    }
}
