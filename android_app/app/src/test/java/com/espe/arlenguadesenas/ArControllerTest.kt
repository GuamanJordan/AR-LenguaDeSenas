package com.espe.arlenguadesenas

import com.espe.arlenguadesenas.ar.Avatar3DController
import com.espe.arlenguadesenas.ar.Avatar3DRig
import com.espe.arlenguadesenas.ar.PlaneAnchorHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArControllerTest {

    @Test
    fun testPlaneAnchorHelperProjectsAndClampsCoordinates() {
        val helper = PlaneAnchorHelper()
        val center = helper.calculateAnchorCoordinates(540f, 960f, 1080, 1920)
        assertEquals(0f, center.x, 0.01f)
        assertEquals(-0.10f, center.y, 0.01f)
        assertTrue(helper.isPlaneDetected)

        val clamped = helper.calculateAnchorCoordinates(5000f, -500f, 1080, 1920)
        assertEquals(0.75f, clamped.x, 0.001f)
        assertEquals(0.45f, clamped.y, 0.001f)
    }

    @Test
    fun testAvatar3DControllerStateTransitionsAndSpeedClamp() {
        val controller = Avatar3DController()
        assertEquals(Avatar3DController.PlaybackState.IDLE, controller.currentState)

        controller.playSignAnimation("GRACIAS")
        assertEquals(Avatar3DController.PlaybackState.PLAYING, controller.currentState)
        assertEquals("GRACIAS", controller.activeGloss)

        controller.pause()
        assertEquals(Avatar3DController.PlaybackState.PAUSED, controller.currentState)

        controller.resume()
        assertEquals(Avatar3DController.PlaybackState.PLAYING, controller.currentState)

        controller.repeat()
        assertEquals(1, controller.repeatCounter)

        controller.setSpeed(5.0f)
        assertEquals(2.0f, controller.playbackSpeed, 0.001f)
        controller.setSpeed(0.1f)
        assertEquals(0.25f, controller.playbackSpeed, 0.001f)
    }

    @Test
    fun testAvatar3DRigSkinWeightsAndSignEvaluations() {
        val rig = Avatar3DRig()
        // Puntos representativos: pelvis, cabeza, brazo derecho y dedo índice derecho
        val sampleVertices = floatArrayOf(
            0.0f, 0.50f, 0.0f,
            0.0f, 1.65f, 0.02f,
            -0.30f, 1.25f, -0.07f,
            -0.63f, 0.93f, -0.05f
        )
        val (joints, weights) = rig.computeSkinWeights(sampleVertices)
        assertEquals(16, joints.size)
        assertEquals(16, weights.size)

        for (v in 0 until 4) {
            var sum = 0f
            for (k in 0 until 4) {
                val j = joints[v * 4 + k].toInt()
                val w = weights[v * 4 + k]
                assertTrue(j in 0 until Avatar3DRig.BONE_COUNT)
                assertTrue(w >= 0f)
                sum += w
            }
            assertEquals(1.0f, sum, 0.001f)
        }

        val glosses = listOf(
            "HOLA", "BUENOS DÍAS", "BUENAS TARDES", "BUENAS NOCHES",
            "CHAO", "¿CÓMO ESTÁS?", "MUCHO GUSTO", "GRACIAS",
            "POR FAVOR", "DE NADA", "AYUDA", "SÍ", "NO", "TE QUIERO"
        )
        for (gloss in glosses) {
            rig.evaluateSignAnimation(gloss, 0.75f)
            assertEquals(Avatar3DRig.BONE_COUNT * 16, rig.skinMatrices.size)
            assertTrue(rig.skinMatrices.all { it.isFinite() })
        }
    }
}
