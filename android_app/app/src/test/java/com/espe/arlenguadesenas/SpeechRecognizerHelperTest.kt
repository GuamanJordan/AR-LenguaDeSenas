package com.espe.arlenguadesenas

import android.speech.SpeechRecognizer
import com.espe.arlenguadesenas.speech.SpeechRecognizerHelper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechRecognizerHelperTest {

    @Test
    fun testMapErrorToMessageReturnsReadableSpanishMessages() {
        val codes = listOf(
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            10,
            11,
            12,
            13
        )

        for (code in codes) {
            val msg = SpeechRecognizerHelper.mapErrorToMessage(code)
            assertTrue("Mensaje vacío para error $code", msg.isNotBlank())
            assertFalse("No debe exponer código crudo en error conocido $code", msg.startsWith("Código de error STT"))
        }

        val unknownMsg = SpeechRecognizerHelper.mapErrorToMessage(999)
        assertTrue(unknownMsg.contains("999"))
    }
}
