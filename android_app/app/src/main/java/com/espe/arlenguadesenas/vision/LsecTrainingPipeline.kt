package com.espe.arlenguadesenas.vision

import kotlin.math.roundToInt
import kotlin.random.Random

/** Resultado de una seña en la evaluación. [accuracy] es null si no tuvo grabaciones de prueba. */
data class ClassResult(val gloss: String, val testRecordings: Int, val correctRecordings: Int) {
    val accuracy: Float? get() = if (testRecordings == 0) null else correctRecordings.toFloat() / testRecordings
}

/** Una confusión frecuente: cuadros de [actual] que la red clasificó como [predicted]. */
data class Confusion(val actual: String, val predicted: String, val share: Float)

/**
 * Informe de evaluación. Se evalúa con grabaciones completas que no se usaron para entrenar:
 * los cuadros de una misma grabación son casi iguales y, mezclados, inflarían la precisión.
 *
 * - [recordingAccuracy]: grabaciones bien reconocidas por mayoría de cuadros (lo que ve el usuario,
 *   porque la app vota entre varios cuadros antes de mostrar una seña).
 * - [frameAccuracy]: cuadros sueltos bien clasificados.
 * - [confusion]: matriz de cuadros, fila = seña real, columna = seña predicha.
 */
class EvaluationReport(
    val glosses: List<String>,
    val createdAt: Long,
    val trainRecordings: Int,
    val testRecordings: Int,
    val trainFrames: Int,
    val testFrames: Int,
    val recordingAccuracy: Float?,
    val frameAccuracy: Float?,
    val perClass: List<ClassResult>,
    val confusion: Array<IntArray>
) {
    /** Las confusiones más frecuentes entre señas distintas, de mayor a menor. */
    fun topConfusions(limit: Int = 5, minShare: Float = 0.10f): List<Confusion> {
        val result = mutableListOf<Confusion>()
        for (actual in glosses.indices) {
            val rowTotal = confusion[actual].sum()
            if (rowTotal == 0) continue
            for (predicted in glosses.indices) {
                if (predicted == actual) continue
                val share = confusion[actual][predicted].toFloat() / rowTotal
                if (share >= minShare) result.add(Confusion(glosses[actual], glosses[predicted], share))
            }
        }
        return result.sortedByDescending { it.share }.take(limit)
    }

    /** Texto plano clave=valor, sin dependencias de Android, para guardar y exportar. */
    fun serialize(): String = buildString {
        appendLine("LSEC-REPORT 1")
        appendLine("glosses=" + glosses.joinToString("|"))
        appendLine("createdAt=$createdAt")
        appendLine("trainRecordings=$trainRecordings")
        appendLine("testRecordings=$testRecordings")
        appendLine("trainFrames=$trainFrames")
        appendLine("testFrames=$testFrames")
        appendLine("recordingAccuracy=${recordingAccuracy ?: ""}")
        appendLine("frameAccuracy=${frameAccuracy ?: ""}")
        for (c in perClass) appendLine("class=${c.gloss}|${c.testRecordings}|${c.correctRecordings}")
        for (row in confusion) appendLine("confusion=" + row.joinToString(","))
    }

    companion object {
        fun parse(text: String): EvaluationReport? = try {
            val lines = text.lines()
            if (lines.firstOrNull() != "LSEC-REPORT 1") null else {
                val values = mutableMapOf<String, String>()
                val classes = mutableListOf<ClassResult>()
                val rows = mutableListOf<IntArray>()
                for (line in lines.drop(1)) {
                    val key = line.substringBefore('=', "")
                    val value = line.substringAfter('=', "")
                    when (key) {
                        "class" -> value.split('|').let { classes.add(ClassResult(it[0], it[1].toInt(), it[2].toInt())) }
                        "confusion" -> rows.add(value.split(',').map { it.toInt() }.toIntArray())
                        "" -> Unit
                        else -> values[key] = value
                    }
                }
                EvaluationReport(
                    glosses = values.getValue("glosses").split('|'),
                    createdAt = values.getValue("createdAt").toLong(),
                    trainRecordings = values.getValue("trainRecordings").toInt(),
                    testRecordings = values.getValue("testRecordings").toInt(),
                    trainFrames = values.getValue("trainFrames").toInt(),
                    testFrames = values.getValue("testFrames").toInt(),
                    recordingAccuracy = values["recordingAccuracy"]?.toFloatOrNull(),
                    frameAccuracy = values["frameAccuracy"]?.toFloatOrNull(),
                    perClass = classes,
                    confusion = rows.toTypedArray()
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Entrenamiento conjunto y evaluación honesta del clasificador LSEC.
 *
 * 1. Separa por seña un 20 % de las grabaciones (al menos una si la seña tiene dos o más).
 * 2. Entrena una red nueva con el resto y la evalúa con las grabaciones separadas.
 * 3. Entrena la red final con todas las grabaciones: es la que usa la app.
 */
class LsecTrainingPipeline(
    private val glosses: List<String>,
    private val epochs: Int = 25,
    private val seed: Long = 42L,
    private val testFraction: Float = 0.2f
) {
    companion object {
        /** Grabaciones mínimas por seña para que cuente en el entrenamiento y la evaluación. */
        const val MIN_RECORDINGS_PER_SIGN = 2

        /** Grabaciones recomendadas por seña en la fase de pruebas. */
        const val TARGET_RECORDINGS_PER_SIGN = 5

        /** Hace falta al menos dos señas con el mínimo de grabaciones para entrenar. */
        fun canTrain(counts: Map<String, Int>): Boolean =
            counts.count { it.value >= MIN_RECORDINGS_PER_SIGN } >= 2
    }

    enum class Phase { EVALUATING, TRAINING_FINAL }

    class Result(val model: LsecMlp, val report: EvaluationReport)

    /** Separa grabaciones de prueba por seña, de forma reproducible. */
    fun split(recordings: List<SignRecording>): Pair<List<SignRecording>, List<SignRecording>> {
        val rng = Random(seed)
        val train = mutableListOf<SignRecording>()
        val test = mutableListOf<SignRecording>()
        for ((_, list) in recordings.groupBy { it.gloss }.toSortedMap()) {
            val shuffled = list.sortedBy { it.id }.shuffled(rng)
            val nTest = if (shuffled.size >= MIN_RECORDINGS_PER_SIGN) {
                (shuffled.size * testFraction).roundToInt().coerceIn(1, shuffled.size - 1)
            } else {
                0
            }
            test += shuffled.take(nTest)
            train += shuffled.drop(nTest)
        }
        return train to test
    }

    fun toSamples(recordings: List<SignRecording>): List<LabeledSample> =
        recordings.flatMap { rec ->
            val label = glosses.indexOf(rec.gloss)
            if (label < 0) emptyList() else rec.frames.map { LabeledSample(it, label) }
        }

    fun evaluate(model: LsecMlp, test: List<SignRecording>, trainRecordings: Int, trainFrames: Int): EvaluationReport {
        val n = glosses.size
        val confusion = Array(n) { IntArray(n) }
        val tested = IntArray(n)
        val correct = IntArray(n)
        var frames = 0
        var framesCorrect = 0

        for (rec in test) {
            val actual = glosses.indexOf(rec.gloss)
            if (actual < 0) continue
            val votes = IntArray(n)
            for (frame in rec.frames) {
                val predicted = model.predict(frame).first
                confusion[actual][predicted]++
                votes[predicted]++
                frames++
                if (predicted == actual) framesCorrect++
            }
            tested[actual]++
            if (votes.indices.maxByOrNull { votes[it] } == actual) correct[actual]++
        }

        val totalTested = tested.sum()
        return EvaluationReport(
            glosses = glosses,
            createdAt = System.currentTimeMillis(),
            trainRecordings = trainRecordings,
            testRecordings = totalTested,
            trainFrames = trainFrames,
            testFrames = frames,
            recordingAccuracy = if (totalTested == 0) null else correct.sum().toFloat() / totalTested,
            frameAccuracy = if (frames == 0) null else framesCorrect.toFloat() / frames,
            perClass = glosses.indices.map { ClassResult(glosses[it], tested[it], correct[it]) },
            confusion = confusion
        )
    }

    /**
     * Ejecuta todo el proceso. [onProgress] recibe la fase y el avance total (0–100);
     * puede lanzar una excepción para cancelar.
     */
    fun run(recordings: List<SignRecording>, onProgress: (Phase, Int) -> Unit = { _, _ -> }): Result {
        val usable = recordings.filter { it.gloss in glosses && it.frames.isNotEmpty() }
        val (train, test) = split(usable)
        val trainSamples = toSamples(train)
        require(trainSamples.isNotEmpty()) { "No hay grabaciones para entrenar" }

        val evalModel = LsecMlp.random(seed, glosses.size)
        evalModel.train(trainSamples, epochs, seed = seed) { e -> onProgress(Phase.EVALUATING, e * 50 / epochs) }
        val report = evaluate(evalModel, test, train.size, trainSamples.size)

        val finalModel = LsecMlp.random(seed + 1, glosses.size)
        finalModel.train(toSamples(usable), epochs, seed = seed + 1) { e ->
            onProgress(Phase.TRAINING_FINAL, 50 + e * 50 / epochs)
        }
        return Result(finalModel, report)
    }
}

/** Mide cuánto tarda en procesarse cada cuadro de cámara (MediaPipe + clasificación). */
class LatencyMeter(private val capacity: Int = 300) {
    private val values = LongArray(capacity)
    private var count = 0
    private var next = 0

    @Synchronized
    fun record(ms: Long) {
        values[next] = ms
        next = (next + 1) % capacity
        if (count < capacity) count++
    }

    @Synchronized
    fun reset() {
        count = 0
        next = 0
    }

    /** Promedio y percentil 95 de los últimos cuadros; null si aún no hay mediciones. */
    @Synchronized
    fun stats(): LatencyStats? {
        if (count == 0) return null
        val sorted = values.copyOf(count).sorted()
        val p95Index = ((count - 1) * 0.95).roundToInt()
        return LatencyStats(count, sorted.average().toFloat(), sorted[p95Index])
    }
}

data class LatencyStats(val frames: Int, val averageMs: Float, val p95Ms: Long)

/** Mediciones compartidas entre el analizador de cámara y el laboratorio. */
object LsecTelemetry {
    val frameLatency = LatencyMeter()
}
