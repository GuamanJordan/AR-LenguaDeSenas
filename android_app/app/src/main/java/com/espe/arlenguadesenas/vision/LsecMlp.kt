package com.espe.arlenguadesenas.vision

import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

/** Un cuadro de entrenamiento: vector de 128 características y el índice de su seña. */
class LabeledSample(val features: FloatArray, val label: Int)

/**
 * Red neuronal densa 128 → 128 → 64 → 14 (ReLU, ReLU, Softmax) sin dependencias de Android,
 * para poder entrenarla en el teléfono y probarla en la computadora.
 *
 * El formato binario es el de `lsec_nn_weights.bin`: cabecera "LSEC", dimensiones y pesos
 * en float32 little-endian (w1, b1, w2, b2, w3, b3).
 */
class LsecMlp(
    val inputDim: Int = INPUT_DIM,
    val hidden1: Int = 128,
    val hidden2: Int = 64,
    val numClasses: Int = 14
) {
    val w1 = FloatArray(inputDim * hidden1)
    val b1 = FloatArray(hidden1)
    val w2 = FloatArray(hidden1 * hidden2)
    val b2 = FloatArray(hidden2)
    val w3 = FloatArray(hidden2 * numClasses)
    val b3 = FloatArray(numClasses)

    companion object {
        const val INPUT_DIM = 128
        private const val MAGIC = "LSEC"

        /** Red nueva con inicialización He, reproducible con [seed]. */
        fun random(seed: Long, numClasses: Int = 14): LsecMlp {
            val net = LsecMlp(numClasses = numClasses)
            val rng = Random(seed)
            fun fill(arr: FloatArray, fanIn: Int) {
                val std = sqrt(2.0 / fanIn).toFloat()
                for (i in arr.indices) arr[i] = gaussian(rng) * std
            }
            fill(net.w1, net.inputDim)
            fill(net.w2, net.hidden1)
            fill(net.w3, net.hidden2)
            return net
        }

        fun read(stream: InputStream): LsecMlp {
            val buffer = ByteBuffer.wrap(stream.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            val magic = ByteArray(4).also { buffer.get(it) }
            check(String(magic, Charsets.US_ASCII) == MAGIC) { "Formato de modelo LSEC inválido" }
            val inDim = buffer.int
            val h1 = buffer.int
            val h2 = buffer.int
            val outDim = buffer.int
            buffer.int // número de capas
            val net = LsecMlp(inDim, h1, h2, outDim)
            for (arr in net.parameters()) for (i in arr.indices) arr[i] = buffer.float
            return net
        }

        private fun gaussian(rng: Random): Float {
            // Box-Muller
            val u1 = rng.nextDouble().coerceAtLeast(1e-12)
            val u2 = rng.nextDouble()
            return (sqrt(-2.0 * kotlin.math.ln(u1)) * kotlin.math.cos(2 * Math.PI * u2)).toFloat()
        }
    }

    private fun parameters() = listOf(w1, b1, w2, b2, w3, b3)

    fun write(out: OutputStream) {
        val floats = parameters().sumOf { it.size }
        val buffer = ByteBuffer.allocate(4 + 20 + floats * 4).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(MAGIC.toByteArray(Charsets.US_ASCII))
        buffer.putInt(inputDim)
        buffer.putInt(hidden1)
        buffer.putInt(hidden2)
        buffer.putInt(numClasses)
        buffer.putInt(3)
        for (arr in parameters()) for (v in arr) buffer.putFloat(v)
        out.write(buffer.array())
    }

    fun copy(): LsecMlp {
        val net = LsecMlp(inputDim, hidden1, hidden2, numClasses)
        parameters().zip(net.parameters()).forEach { (src, dst) -> src.copyInto(dst) }
        return net
    }

    /** Probabilidades de cada seña para un vector de características. */
    fun probabilities(features: FloatArray): FloatArray {
        val a1 = FloatArray(hidden1)
        val a2 = FloatArray(hidden2)
        val probs = FloatArray(numClasses)
        forward(features, a1, a2, probs)
        return probs
    }

    /** Índice de la seña más probable y su probabilidad. */
    fun predict(features: FloatArray): Pair<Int, Float> {
        val probs = probabilities(features)
        var best = 0
        for (j in 1 until numClasses) if (probs[j] > probs[best]) best = j
        return best to probs[best]
    }

    private fun forward(x: FloatArray, a1: FloatArray, a2: FloatArray, probs: FloatArray) {
        for (j in 0 until hidden1) {
            var sum = b1[j]
            for (i in 0 until inputDim) sum += x[i] * w1[i * hidden1 + j]
            a1[j] = max(0f, sum)
        }
        for (j in 0 until hidden2) {
            var sum = b2[j]
            for (i in 0 until hidden1) sum += a1[i] * w2[i * hidden2 + j]
            a2[j] = max(0f, sum)
        }
        var maxLogit = Float.NEGATIVE_INFINITY
        for (j in 0 until numClasses) {
            var sum = b3[j]
            for (i in 0 until hidden2) sum += a2[i] * w3[i * numClasses + j]
            probs[j] = sum
            if (sum > maxLogit) maxLogit = sum
        }
        var total = 0f
        for (j in 0 until numClasses) {
            probs[j] = exp((probs[j] - maxLogit).toDouble()).toFloat()
            total += probs[j]
        }
        for (j in 0 until numClasses) probs[j] /= total
    }

    /**
     * Entrena con muestras de todas las señas a la vez (descenso de gradiente estocástico).
     * Cada época mezcla las muestras y repite las de las señas con menos cuadros, para que
     * ninguna seña domine. Devuelve la precisión sobre las mismas muestras de entrenamiento.
     *
     * @param onEpoch se llama al terminar cada época con su número (desde 1).
     */
    fun train(
        samples: List<LabeledSample>,
        epochs: Int = 25,
        learningRate: Float = 0.01f,
        seed: Long = 7L,
        onEpoch: (Int) -> Unit = {}
    ): Float {
        if (samples.isEmpty()) return 0f
        val rng = Random(seed)
        val byClass = samples.groupBy { it.label }
        val perClass = byClass.values.maxOf { it.size }

        val a1 = FloatArray(hidden1)
        val a2 = FloatArray(hidden2)
        val probs = FloatArray(numClasses)
        val d3 = FloatArray(numClasses)
        val d2 = FloatArray(hidden2)
        val d1 = FloatArray(hidden1)

        for (epoch in 1..epochs) {
            // Balanceo: cada seña aporta el mismo número de cuadros por época
            val order = ArrayList<LabeledSample>(perClass * byClass.size)
            for (list in byClass.values) {
                for (k in 0 until perClass) order.add(list[k % list.size])
            }
            order.shuffle(rng)
            // Tasa de aprendizaje que baja de forma lineal hasta el 20 % al final
            val lr = learningRate * (1f - 0.8f * (epoch - 1) / epochs.coerceAtLeast(1))

            for (sample in order) {
                val x = sample.features
                forward(x, a1, a2, probs)

                for (j in 0 until numClasses) d3[j] = probs[j] - if (j == sample.label) 1f else 0f
                for (i in 0 until hidden2) {
                    if (a2[i] <= 0f) { d2[i] = 0f; continue }
                    var sum = 0f
                    for (j in 0 until numClasses) sum += d3[j] * w3[i * numClasses + j]
                    d2[i] = sum
                }
                for (i in 0 until hidden1) {
                    if (a1[i] <= 0f) { d1[i] = 0f; continue }
                    var sum = 0f
                    for (j in 0 until hidden2) sum += d2[j] * w2[i * hidden2 + j]
                    d1[i] = sum
                }

                for (i in 0 until hidden2) {
                    val ai = a2[i]
                    if (ai == 0f) continue
                    for (j in 0 until numClasses) w3[i * numClasses + j] -= lr * ai * d3[j]
                }
                for (j in 0 until numClasses) b3[j] -= lr * d3[j]
                for (i in 0 until hidden1) {
                    val ai = a1[i]
                    if (ai == 0f) continue
                    for (j in 0 until hidden2) w2[i * hidden2 + j] -= lr * ai * d2[j]
                }
                for (j in 0 until hidden2) b2[j] -= lr * d2[j]
                for (i in 0 until inputDim) {
                    val xi = x[i]
                    if (xi == 0f) continue
                    for (j in 0 until hidden1) w1[i * hidden1 + j] -= lr * xi * d1[j]
                }
                for (j in 0 until hidden1) b1[j] -= lr * d1[j]
            }
            onEpoch(epoch)
        }

        return samples.count { predict(it.features).first == it.label }.toFloat() / samples.size
    }
}
