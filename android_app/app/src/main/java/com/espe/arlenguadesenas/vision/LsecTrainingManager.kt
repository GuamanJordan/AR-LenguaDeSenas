package com.espe.arlenguadesenas.vision

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File


/**
 * Guía fonológica y visual para una seña de la Lengua de Señas Ecuatoriana (LSEC).
 * Contiene descripción anatómica paso a paso de GioSEÑAS y el Diccionario CONADIS.
 */
data class LsecSignGuide(
    val id: String,
    val name: String,
    val title: String,
    val description: String,
    val steps: List<String>,
    val emoji: String,
    val isBimanual: Boolean,
    val category: String
)

/**
 * Estado de una grabación: cuenta regresiva, grabación de 5 s y grabación terminada.
 */
sealed class CalibrationState {
    object Idle : CalibrationState()
    data class Countdown(val secondsLeft: Int) : CalibrationState()
    data class Recording(val secondsLeft: Float, val sampleCount: Int) : CalibrationState()
    data class Completed(val capturedCount: Int, val signName: String) : CalibrationState()
}

/**
 * Gestor del Modo Estudio de Calibración y Entrenamiento Guiado LSEC.
 * Permite al usuario seleccionar una seña, ver la guía visual detallada,
 * grabar 5 segundos con MediaPipe, guardar cada grabación en el teléfono y
 * entrenar la red con las grabaciones de todas las señas a la vez (fase de pruebas).
 */
class LsecTrainingManager(
    private val context: Context,
    private val classifier: LsecNeuralClassifier
) {

    val catalog: List<LsecSignGuide> = listOf(
        LsecSignGuide(
            id = "HOLA",
            name = "HOLA",
            title = "Saludo Frontal Oscilante",
            description = "Mano a la altura de la sien con la palma abierta hacia el frente. Realiza un movimiento oscilante lateral amigable.",
            steps = listOf(
                "1. Levanta la mano dominante a la altura de la oreja o sien.",
                "2. Abre los 5 dedos con la palma orientada a la cámara.",
                "3. Oscila suavemente de izquierda a derecha 2 o 3 veces."
            ),
            emoji = "👋",
            isBimanual = false,
            category = "Saludos"
        ),
        LsecSignGuide(
            id = "BUENOS DÍAS",
            name = "BUENOS DÍAS",
            title = "Saludo Matutino Compuesto",
            description = "Mano en la barbilla o pecho ('Bueno') y luego se abre hacia el frente simulando la salida del sol ('Día').",
            steps = listOf(
                "1. Toca la barbilla o el pecho con las yemas de la mano abierta.",
                "2. Desplaza la mano hacia adelante y arriba suavemente.",
                "3. Mantén la palma orientada hacia ti o hacia el cielo."
            ),
            emoji = "🌅",
            isBimanual = false,
            category = "Saludos"
        ),
        LsecSignGuide(
            id = "BUENAS TARDES",
            name = "BUENAS TARDES",
            title = "Saludo Vespertino Bimanual",
            description = "Brazo base horizontal frente al pecho (horizonte). La mano dominante apoya su codo e inclina el antebrazo simulando el atardecer.",
            steps = listOf(
                "1. Coloca el brazo no dominante horizontal frente a tu pecho.",
                "2. Apoya el codo dominante sobre los dedos o dorso de la mano base.",
                "3. Inclina suavemente la mano dominante hacia abajo en ángulo de 45°."
            ),
            emoji = "☀️",
            isBimanual = true,
            category = "Saludos"
        ),
        LsecSignGuide(
            id = "BUENAS NOCHES",
            name = "BUENAS NOCHES",
            title = "Saludo Nocturno Bimanual",
            description = "Ambas manos abiertas frente al rostro bajan y se cruzan cerrándose suavemente, representando el anochecer.",
            steps = listOf(
                "1. Ubica ambas manos a la altura de las mejillas con palmas al frente.",
                "2. Desciende ambas manos cruzándolas frente al pecho.",
                "3. Cierra o relaja los dedos al cruzarse simulando la noche."
            ),
            emoji = "🌙",
            isBimanual = true,
            category = "Saludos"
        ),
        LsecSignGuide(
            id = "CHAO",
            name = "CHAO",
            title = "Despedida Oscilante",
            description = "Mano levantada a la altura del hombro abriendo y cerrando los dedos suavemente en ademán de despedida.",
            steps = listOf(
                "1. Levanta la mano dominante al frente.",
                "2. Flexiona y extiende las puntas de los 4 dedos hacia la palma repetidamente."
            ),
            emoji = "🙋",
            isBimanual = false,
            category = "Saludos"
        ),
        LsecSignGuide(
            id = "¿CÓMO ESTÁS?",
            name = "¿CÓMO ESTÁS?",
            title = "Pregunta de Bienestar Bimanual",
            description = "Ambas manos abiertas con palmas hacia arriba giran o se desplazan ligeramente al frente con expresión interrogativa.",
            steps = listOf(
                "1. Coloca ambas manos al nivel del abdomen con palmas hacia arriba.",
                "2. Muévelas suavemente hacia adelante o en pequeño círculo amigable."
            ),
            emoji = "🤝",
            isBimanual = true,
            category = "Preguntas"
        ),
        LsecSignGuide(
            id = "MUCHO GUSTO",
            name = "MUCHO GUSTO",
            title = "Expresión de Cortesía",
            description = "Mano dominante sobre el corazón con un giro circular suave, denotando agrado de conocer a alguien.",
            steps = listOf(
                "1. Apoya la palma abierta sobre el pecho izquierdo.",
                "2. Realiza un movimiento circular suave en sentido horario."
            ),
            emoji = "😊",
            isBimanual = false,
            category = "Cortesía"
        ),
        LsecSignGuide(
            id = "GRACIAS",
            name = "GRACIAS",
            title = "Agradecimiento desde la Barbilla",
            description = "Yemas de los dedos de la mano dominante tocan la barbilla o boca y se proyectan hacia el frente con la palma hacia arriba.",
            steps = listOf(
                "1. Toca la barbilla con las yemas de los dedos juntos.",
                "2. Desplaza la mano hacia adelante en dirección a la otra persona."
            ),
            emoji = "🙏",
            isBimanual = false,
            category = "Cortesía"
        ),
        LsecSignGuide(
            id = "POR FAVOR",
            name = "POR FAVOR",
            title = "Petición Amable",
            description = "Palma plana sobre el centro del pecho rotando suavemente en sentido horario.",
            steps = listOf(
                "1. Coloca la palma de la mano dominante sobre el centro del esternón.",
                "2. Frota en círculo suave con los dedos juntos."
            ),
            emoji = "🤲",
            isBimanual = false,
            category = "Cortesía"
        ),
        LsecSignGuide(
            id = "DE NADA",
            name = "DE NADA",
            title = "Respuesta de Cortesía",
            description = "Mano a la altura de la mejilla con el pulgar rozando o desplazando la palma hacia afuera con calidez.",
            steps = listOf(
                "1. Mano cerca de la barbilla o mejilla.",
                "2. Mueve suavemente la mano hacia un lado abriéndola en señal de cortesía."
            ),
            emoji = "✨",
            isBimanual = false,
            category = "Cortesía"
        ),
        LsecSignGuide(
            id = "AYUDA",
            name = "AYUDA",
            title = "Solicitud de Asistencia Bimanual",
            description = "Mano base plana con palma hacia arriba. Mano dominante en puño con pulgar erguido sobre la palma base, ambas suben juntas.",
            steps = listOf(
                "1. Palma no dominante extendida horizontal hacia arriba.",
                "2. Mano dominante en puño con pulgar arriba (👍) apoyada sobre la palma base.",
                "3. Eleva ambas manos juntas unos centímetros hacia arriba."
            ),
            emoji = "🆘",
            isBimanual = true,
            category = "Emergencia"
        ),
        LsecSignGuide(
            id = "SÍ",
            name = "SÍ",
            title = "Afirmación Gestual",
            description = "Mano cerrada en puño asintiendo verticalmente (arriba hacia abajo) simulando el movimiento de cabeza.",
            steps = listOf(
                "1. Cierra la mano en puño frente a ti.",
                "2. Flexiona la muñeca hacia abajo y arriba dos veces (asentimiento)."
            ),
            emoji = "👍",
            isBimanual = false,
            category = "Respuestas"
        ),
        LsecSignGuide(
            id = "NO",
            name = "NO",
            title = "Negación Dactilar Oscilante",
            description = "Dedo índice extendido (o índice y medio) oscilando de lado a lado con energía.",
            steps = listOf(
                "1. Extiende el dedo índice con los demás dedos doblados.",
                "2. Oscila rápidamente el índice a la izquierda y derecha."
            ),
            emoji = "☝️",
            isBimanual = false,
            category = "Respuestas"
        ),
        LsecSignGuide(
            id = "TE QUIERO",
            name = "TE QUIERO",
            title = "Afecto y Amor LSEC",
            description = "Mano extendida con pulgar, índice y meñique abiertos; medio y anular flexionados sobre la palma.",
            steps = listOf(
                "1. Extiende el pulgar, el índice y el meñique.",
                "2. Flexiona el dedo medio y anular hacia la palma (signo ILY).",
                "3. Orienta la palma hacia el frente con calidez."
            ),
            emoji = "🤟",
            isBimanual = false,
            category = "Afecto"
        )
    )

    private val store = LsecSampleStore(File(context.filesDir, "lsec_dataset"))
    private val reportFile = File(context.filesDir, "lsec_training_report.txt")

    private val _selectedSign = MutableStateFlow(catalog[0])
    val selectedSign: StateFlow<LsecSignGuide> = _selectedSign.asStateFlow()

    private val _state = MutableStateFlow<CalibrationState>(CalibrationState.Idle)
    val state: StateFlow<CalibrationState> = _state.asStateFlow()

    /** Grabaciones guardadas por seña. */
    private val _recordingCounts = MutableStateFlow(store.countsByGloss())
    val recordingCounts: StateFlow<Map<String, Int>> = _recordingCounts.asStateFlow()

    private val _trainingState = MutableStateFlow<TrainingJobState>(TrainingJobState.Idle)
    val trainingState: StateFlow<TrainingJobState> = _trainingState.asStateFlow()

    private val _lastReport = MutableStateFlow(loadReport())
    val lastReport: StateFlow<EvaluationReport?> = _lastReport.asStateFlow()

    val isUsingTrainedModel: Boolean get() = classifier.isCustomModel

    private val currentSamples = mutableListOf<FloatArray>()
    private var recordStartTime = 0L
    private val recordDurationMs = 5000L

    @Synchronized
    fun selectSign(guide: LsecSignGuide) {
        _selectedSign.value = guide
        _state.value = CalibrationState.Idle
        currentSamples.clear()
    }

    @Synchronized
    fun startCountdown() {
        currentSamples.clear()
        _state.value = CalibrationState.Countdown(3)
    }

    @Synchronized
    fun updateCountdown(seconds: Int) {
        if (seconds > 0) {
            _state.value = CalibrationState.Countdown(seconds)
        } else {
            recordStartTime = System.currentTimeMillis()
            _state.value = CalibrationState.Recording(5.0f, 0)
        }
    }

    /**
     * Invocado por HandLandmarkerHelper en cada cuadro analizado.
     * Si la grabación de 5 segundos está activa, agrega el vector de 128 características.
     */
    @Synchronized
    fun onNewFrame(h1: FloatArray?, h2: FloatArray?) {
        val currentState = _state.value
        if (currentState !is CalibrationState.Recording) return

        val remainingMs = recordDurationMs - (System.currentTimeMillis() - recordStartTime)
        if (h1 != null && h1.any { it != 0f }) {
            currentSamples.add(LsecFeatures.build(h1, h2))
        }
        _state.value = if (remainingMs <= 0) {
            CalibrationState.Completed(currentSamples.size, _selectedSign.value.name)
        } else {
            CalibrationState.Recording((remainingMs / 1000f).coerceAtLeast(0f), currentSamples.size)
        }
    }

    /** Guarda la grabación terminada en el teléfono. Devuelve un mensaje para mostrar. */
    @Synchronized
    fun saveRecording(): String {
        val gloss = _selectedSign.value.name
        if (currentSamples.size < MIN_FRAMES_PER_RECORDING) {
            return "Se necesitan al menos $MIN_FRAMES_PER_RECORDING cuadros con la mano detectada."
        }
        store.save(gloss, currentSamples.toList())
        currentSamples.clear()
        _recordingCounts.value = store.countsByGloss()
        _state.value = CalibrationState.Idle
        val count = _recordingCounts.value[gloss] ?: 0
        return "Grabación guardada: $gloss ($count de ${LsecTrainingPipeline.TARGET_RECORDINGS_PER_SIGN})"
    }

    @Synchronized
    fun discardRecording() {
        currentSamples.clear()
        _state.value = CalibrationState.Idle
    }

    @Synchronized
    fun deleteAllRecordings() {
        store.clear()
        _recordingCounts.value = emptyMap()
    }

    fun canTrain(): Boolean = LsecTrainingPipeline.canTrain(_recordingCounts.value)

    /**
     * Entrena con las grabaciones de todas las señas, evalúa y deja el modelo nuevo en uso.
     * Es pesado: llamar fuera del hilo de interfaz. [checkCancelled] puede lanzar para cancelar.
     */
    fun trainWithAllRecordings(checkCancelled: () -> Unit = {}) {
        _trainingState.value = TrainingJobState.Running(TrainingPhase.LOADING, 0)
        try {
            val recordings = store.loadAll()
            val pipeline = LsecTrainingPipeline(LsecNeuralClassifier.CLASSES)
            val result = pipeline.run(recordings) { phase, percent ->
                checkCancelled()
                _trainingState.value = TrainingJobState.Running(
                    if (phase == LsecTrainingPipeline.Phase.EVALUATING) TrainingPhase.EVALUATING else TrainingPhase.TRAINING_FINAL,
                    percent
                )
            }
            classifier.replaceWithTrainedModel(context, result.model)
            reportFile.writeText(result.report.serialize())
            _lastReport.value = result.report
            _trainingState.value = TrainingJobState.Done(result.report)
        } catch (e: kotlinx.coroutines.CancellationException) {
            _trainingState.value = TrainingJobState.Idle
            throw e
        } catch (e: Exception) {
            android.util.Log.e("LSEC_TRAIN", "Error al entrenar", e)
            _trainingState.value = TrainingJobState.Failed(e.message ?: "Error desconocido")
        }
    }

    /** Vuelve al modelo de fábrica. Las grabaciones se conservan. */
    fun resetToFactoryModel() {
        classifier.resetToFactoryWeights(context)
        reportFile.delete()
        _lastReport.value = null
        _trainingState.value = TrainingJobState.Idle
    }

    /** Escribe en [dir] el CSV de grabaciones y el informe; devuelve los archivos creados. */
    fun exportTo(dir: File): List<File> {
        dir.mkdirs()
        val files = mutableListOf<File>()
        val csv = File(dir, "lsec_grabaciones.csv")
        csv.bufferedWriter(Charsets.UTF_8).use { store.exportCsv(it) }
        files += csv
        _lastReport.value?.let { report ->
            val txt = File(dir, "lsec_informe_entrenamiento.txt")
            txt.writeText(report.serialize())
            files += txt
        }
        return files
    }

    private fun loadReport(): EvaluationReport? =
        if (reportFile.exists()) EvaluationReport.parse(reportFile.readText()) else null

    @Synchronized
    fun resetState() {
        currentSamples.clear()
        _state.value = CalibrationState.Idle
    }

    companion object {
        /** Cuadros mínimos con mano detectada para guardar una grabación. */
        const val MIN_FRAMES_PER_RECORDING = 10
    }
}

enum class TrainingPhase { LOADING, EVALUATING, TRAINING_FINAL }

/** Estado del entrenamiento con todas las grabaciones. */
sealed class TrainingJobState {
    object Idle : TrainingJobState()
    data class Running(val phase: TrainingPhase, val percent: Int) : TrainingJobState()
    data class Done(val report: EvaluationReport) : TrainingJobState()
    data class Failed(val message: String) : TrainingJobState()
}
