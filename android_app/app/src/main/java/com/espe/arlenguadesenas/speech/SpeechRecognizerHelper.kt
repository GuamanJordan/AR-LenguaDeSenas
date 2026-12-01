package com.espe.arlenguadesenas.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Helper para reconocimiento de voz en tiempo real (SpeechRecognizer) con soporte de
 * resultados parciales, reintento ante idioma no descargado y fallback mediante Intent del sistema.
 */
class SpeechRecognizerHelper(
    private val context: Context,
    private val onTextResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onPartialResult: (String) -> Unit = {},
    private val onListeningChanged: (Boolean) -> Unit = {}
) {
    private var recognizer: SpeechRecognizer? = null
    private var isListening = false
    private var lastPartialText = ""
    private var retriedDefaultLocale = false

    init {
        ensureRecognizer()
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            return null
        }
        return runCatching {
            SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(createListener())
            }
        }.getOrNull()?.also { recognizer = it }
    }

    fun isDirectRecognizerAvailable(): Boolean = ensureRecognizer() != null

    fun buildRecognizeIntent(languageTag: String = DEFAULT_LANGUAGE_TAG): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Hable claramente para traducir a señas LSEC")
        }
    }

    /**
     * Inicia la escucha en vivo. Retorna true si el reconocedor directo inició;
     * false si no está disponible en el dispositivo (para usar Intent del sistema como respaldo).
     */
    fun startListening(): Boolean {
        val activeRecognizer = ensureRecognizer() ?: run {
            setListeningState(false)
            return false
        }

        if (isListening) {
            activeRecognizer.cancel()
        }

        lastPartialText = ""
        retriedDefaultLocale = false
        return try {
            setListeningState(true)
            activeRecognizer.startListening(buildRecognizeIntent(DEFAULT_LANGUAGE_TAG))
            true
        } catch (_: SecurityException) {
            setListeningState(false)
            onError("Permiso de micrófono requerido")
            true
        } catch (_: Exception) {
            setListeningState(false)
            false
        }
    }

    fun stopListening() {
        if (!isListening) return
        recognizer?.stopListening()
        setListeningState(false)
    }

    fun cancelListening() {
        recognizer?.cancel()
        setListeningState(false)
    }

    private fun setListeningState(listening: Boolean) {
        if (isListening != listening) {
            isListening = listening
            onListeningChanged(listening)
        }
    }

    private fun createListener() = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            setListeningState(false)
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val recognizedText = matches
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
                ?: lastPartialText.trim()
            lastPartialText = ""
            onTextResult(recognizedText)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partials = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = partials?.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            if (partial.isNotEmpty()) {
                lastPartialText = partial
                onPartialResult(partial)
            }
        }

        override fun onError(error: Int) {
            // Si es-EC no está disponible offline, reintentar una vez con el idioma por defecto del dispositivo
            val isLangError = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
            if (isLangError && !retriedDefaultLocale) {
                retriedDefaultLocale = true
                val fallbackLocale = Locale.getDefault().toLanguageTag().ifBlank { "es-ES" }
                recognizer?.cancel()
                recognizer?.startListening(buildRecognizeIntent(fallbackLocale))
                return
            }

            setListeningState(false)

            // Si ya se capturó texto parcial antes de un timeout/no-match, aprovecharlo
            val canRecoverPartial = (error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                lastPartialText.isNotBlank()
            if (canRecoverPartial) {
                val recovered = lastPartialText.trim()
                lastPartialText = ""
                onTextResult(recovered)
                return
            }

            lastPartialText = ""
            if (error == SpeechRecognizer.ERROR_CLIENT || error == 11) {
                recognizer?.destroy()
                recognizer = null
            }
            onError(mapErrorToMessage(error))
        }

        override fun onReadyForSpeech(params: Bundle?) {
            setListeningState(true)
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            setListeningState(false)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun destroy() {
        setListeningState(false)
        recognizer?.destroy()
        recognizer = null
    }

    companion object {
        const val DEFAULT_LANGUAGE_TAG = "es-EC"

        fun mapErrorToMessage(error: Int): String = when (error) {
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Tiempo de espera de red agotado al reconocer voz"
            SpeechRecognizer.ERROR_NETWORK -> "Error de red en el reconocimiento de voz"
            SpeechRecognizer.ERROR_AUDIO -> "No se pudo acceder al audio del micrófono"
            SpeechRecognizer.ERROR_SERVER -> "El servicio de voz devolvió un error"
            SpeechRecognizer.ERROR_CLIENT -> "Error interno del reconocedor de voz; intente de nuevo"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No se escuchó voz; intente hablar más cerca"
            SpeechRecognizer.ERROR_NO_MATCH -> "No se entendió el audio; intente de nuevo"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "El micrófono está ocupado; intente en un momento"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permiso de micrófono requerido"
            10 -> "Micrófono en uso o bloqueado por otra función"
            11 -> "Servicio de voz desconectado; intente nuevamente"
            12, 13 -> "Idioma de voz no disponible en este dispositivo"
            else -> "No se pudo reconocer la voz (código $error)"
        }
    }
}
