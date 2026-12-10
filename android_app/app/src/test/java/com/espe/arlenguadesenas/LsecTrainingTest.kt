package com.espe.arlenguadesenas

import com.espe.arlenguadesenas.vision.EvaluationReport
import com.espe.arlenguadesenas.vision.LatencyMeter
import com.espe.arlenguadesenas.vision.LabeledSample
import com.espe.arlenguadesenas.vision.LsecFeatures
import com.espe.arlenguadesenas.vision.LsecMlp
import com.espe.arlenguadesenas.vision.LsecSampleStore
import com.espe.arlenguadesenas.vision.LsecTrainingPipeline
import com.espe.arlenguadesenas.vision.SignRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringWriter
import kotlin.random.Random

class LsecTrainingTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val glosses = listOf("HOLA", "GRACIAS", "SÍ", "NO")

    /** Grupos separables: cada seña tiene un centro propio y ruido alrededor. */
    private fun syntheticRecordings(perSign: Int, framesPer: Int, seed: Int = 1): List<SignRecording> {
        val rng = Random(seed)
        val centers = glosses.map { FloatArray(LsecFeatures.SIZE) { rng.nextFloat() } }
        var t = 0L
        return glosses.flatMapIndexed { label, gloss ->
            (0 until perSign).map { r ->
                val frames = (0 until framesPer).map {
                    FloatArray(LsecFeatures.SIZE) { i -> centers[label][i] + (rng.nextFloat() - 0.5f) * 0.1f }
                }
                SignRecording("rec_${gloss}_$r", gloss, t++, frames)
            }
        }
    }

    @Test
    fun store_roundtrip_survives_reopen() {
        val dir = tmp.newFolder("dataset")
        val frames = listOf(FloatArray(128) { it / 128f }, FloatArray(128) { 1f - it / 128f })
        LsecSampleStore(dir).save("BUENOS DÍAS", frames, createdAt = 100L)
        LsecSampleStore(dir).save("BUENOS DÍAS", frames, createdAt = 100L) // mismo instante, otro id
        LsecSampleStore(dir).save("NO", frames.take(1), createdAt = 200L)

        val reopened = LsecSampleStore(dir)
        val all = reopened.loadAll()
        assertEquals(3, all.size)
        assertEquals(3, all.map { it.id }.distinct().size)
        assertEquals(mapOf("BUENOS DÍAS" to 2, "NO" to 1), reopened.countsByGloss())
        assertTrue(all[0].frames[1].contentEquals(frames[1]))

        assertTrue(reopened.delete(all.last().id))
        assertEquals(2, reopened.loadAll().size)
        reopened.clear()
        assertTrue(reopened.loadAll().isEmpty())
    }

    @Test
    fun store_ignores_damaged_files() {
        val dir = tmp.newFolder("dataset")
        val store = LsecSampleStore(dir)
        store.save("SÍ", listOf(FloatArray(128)))
        File(dir, "roto.lsrec").writeText("LSEC-REC 1\nSÍ\n5\n3\n1,2,3\n")
        assertEquals(1, store.loadAll().size)
    }

    @Test
    fun csv_export_has_header_and_one_row_per_frame() {
        val store = LsecSampleStore(tmp.newFolder("dataset"))
        store.save("HOLA", listOf(FloatArray(128), FloatArray(128)))
        store.save("NO", listOf(FloatArray(128)))
        val out = StringWriter()
        store.exportCsv(out)
        val lines = out.toString().trim().lines()
        assertEquals(4, lines.size)
        assertEquals(3 + 128, lines[0].split(',').size)
        assertTrue(lines[1].contains(",\"HOLA\",0,"))
    }

    @Test
    fun model_binary_roundtrip_keeps_predictions() {
        val net = LsecMlp.random(seed = 3)
        val bytes = ByteArrayOutputStream().also { net.write(it) }.toByteArray()
        val loaded = LsecMlp.read(ByteArrayInputStream(bytes))
        val x = FloatArray(128) { (it % 7) / 7f }
        assertTrue(net.probabilities(x).contentEquals(loaded.probabilities(x)))
        assertEquals(1f, loaded.probabilities(x).sum(), 1e-4f)
    }

    @Test
    fun factory_asset_loads_with_expected_shape() {
        val asset = listOf(File("src/main/assets/lsec_nn_weights.bin"), File("app/src/main/assets/lsec_nn_weights.bin"))
            .first { it.exists() }
        val net = asset.inputStream().use { LsecMlp.read(it) }
        assertEquals(128, net.inputDim)
        assertEquals(14, net.numClasses)
    }

    @Test
    fun split_is_by_whole_recording_and_keeps_every_sign_in_training() {
        val recs = syntheticRecordings(perSign = 5, framesPer = 3)
        val (train, test) = LsecTrainingPipeline(glosses).split(recs)
        assertTrue(train.map { it.id }.intersect(test.map { it.id }.toSet()).isEmpty())
        assertEquals(recs.size, train.size + test.size)
        for (g in glosses) {
            assertEquals(1, test.count { it.gloss == g })
            assertEquals(4, train.count { it.gloss == g })
        }
        // Una seña con una sola grabación no entra en la prueba
        val (train2, test2) = LsecTrainingPipeline(glosses).split(recs.filter { it.gloss != "NO" } + recs.first { it.gloss == "NO" })
        assertEquals(0, test2.count { it.gloss == "NO" })
        assertEquals(1, train2.count { it.gloss == "NO" })
    }

    @Test
    fun joint_training_learns_all_signs_without_forgetting() {
        val recs = syntheticRecordings(perSign = 5, framesPer = 20)
        val result = LsecTrainingPipeline(glosses, epochs = 15).run(recs)
        val report = result.report
        assertNotNull(report.recordingAccuracy)
        assertTrue("precisión ${report.recordingAccuracy}", report.recordingAccuracy!! >= 0.9f)
        // Ninguna seña queda olvidada
        report.perClass.forEach { assertEquals(it.gloss, 1f, it.accuracy!!, 0f) }

        // El modelo final reconoce cada seña con sus propios datos
        val pipeline = LsecTrainingPipeline(glosses)
        val samples = pipeline.toSamples(recs)
        val correct = samples.count { result.model.predict(it.features).first == it.label }
        assertTrue(correct.toFloat() / samples.size >= 0.95f)
    }

    @Test
    fun training_with_class_imbalance_still_learns_minority_sign() {
        val rng = Random(9)
        val a = FloatArray(128) { 0.2f }
        val b = FloatArray(128) { 0.8f }
        val samples = List(200) { LabeledSample(FloatArray(128) { i -> a[i] + rng.nextFloat() * 0.05f }, 0) } +
            List(10) { LabeledSample(FloatArray(128) { i -> b[i] + rng.nextFloat() * 0.05f }, 1) }
        val net = LsecMlp.random(seed = 5, numClasses = 2)
        net.train(samples, epochs = 5)
        assertEquals(1, net.predict(FloatArray(128) { 0.82f }).first)
        assertEquals(0, net.predict(FloatArray(128) { 0.21f }).first)
    }

    @Test
    fun confusion_matrix_and_top_confusions() {
        // Una red que siempre responde la seña 0
        val net = LsecMlp(numClasses = 4).apply { b3[0] = 10f }
        val recs = listOf(
            SignRecording("a", "HOLA", 1, List(4) { FloatArray(128) }),
            SignRecording("b", "GRACIAS", 2, List(4) { FloatArray(128) })
        )
        val report = LsecTrainingPipeline(glosses).evaluate(net, recs, trainRecordings = 0, trainFrames = 0)
        assertEquals(0.5f, report.recordingAccuracy!!, 1e-6f)
        assertEquals(4, report.confusion[0][0])
        assertEquals(4, report.confusion[1][0])
        val top = report.topConfusions()
        assertEquals(1, top.size)
        assertEquals("GRACIAS", top[0].actual)
        assertEquals("HOLA", top[0].predicted)
        assertEquals(null, report.perClass.first { it.gloss == "NO" }.accuracy)

        val parsed = EvaluationReport.parse(report.serialize())!!
        assertEquals(report.recordingAccuracy, parsed.recordingAccuracy)
        assertEquals(report.perClass, parsed.perClass)
        assertTrue(report.confusion.zip(parsed.confusion).all { (x, y) -> x.contentEquals(y) })
    }

    @Test
    fun can_train_needs_two_signs_with_two_recordings() {
        assertFalse(LsecTrainingPipeline.canTrain(mapOf("HOLA" to 5)))
        assertFalse(LsecTrainingPipeline.canTrain(mapOf("HOLA" to 5, "NO" to 1)))
        assertTrue(LsecTrainingPipeline.canTrain(mapOf("HOLA" to 2, "NO" to 2)))
    }

    @Test
    fun latency_meter_average_and_p95() {
        val meter = LatencyMeter(capacity = 100)
        assertEquals(null, meter.stats())
        (1..100).forEach { meter.record(it.toLong()) }
        val stats = meter.stats()!!
        assertEquals(50.5f, stats.averageMs, 1e-3f)
        assertEquals(95L, stats.p95Ms)
        meter.record(1000) // desplaza el valor más antiguo
        assertEquals(100, meter.stats()!!.frames)
    }

    @Test
    fun features_include_second_hand_and_wrist_distance() {
        val h1 = FloatArray(63) { 0.1f }
        val h2 = FloatArray(63) { 0.4f }
        val f = LsecFeatures.build(h1, h2)
        assertEquals(0.1f, f[0], 0f)
        assertEquals(0.4f, f[63], 0f)
        assertEquals(0.3f, f[126], 1e-6f)
        assertEquals(0f, LsecFeatures.build(h1, null)[127], 0f)
    }
}
