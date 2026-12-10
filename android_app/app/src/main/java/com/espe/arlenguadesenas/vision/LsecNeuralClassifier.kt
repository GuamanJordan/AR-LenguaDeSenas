package com.espe.arlenguadesenas.vision

import android.content.Context
import com.espe.arlenguadesenas.domain.model.LsecVocabulary

/**
 * Clasificador neuronal de las 14 señas del vocabulario LSEC.
 * Carga el modelo entrenado en el teléfono (laboratorio de entrenamiento) si existe;
 * si no, el modelo de fábrica `lsec_nn_weights.bin`.
 */
class LsecNeuralClassifier(context: Context) {

    companion object {
        const val CUSTOM_WEIGHTS_FILE = "lsec_nn_weights_custom.bin"
        private const val FACTORY_WEIGHTS_ASSET = "lsec_nn_weights.bin"

        /** Orden de salida de la red: el mismo de lsec_classes.json y del vocabulario. */
        val CLASSES: List<String> = LsecVocabulary.signs.map { it.gloss }
    }

    @Volatile
    private var model: LsecMlp? = null

    val isModelLoaded: Boolean get() = model != null

    /** True si se usa un modelo entrenado en este teléfono y no el de fábrica. */
    @Volatile
    var isCustomModel: Boolean = false
        private set

    init {
        loadModel(context)
    }

    fun loadModel(context: Context) {
        try {
            val customFile = context.getFileStreamPath(CUSTOM_WEIGHTS_FILE)
            if (customFile != null && customFile.exists()) {
                model = context.openFileInput(CUSTOM_WEIGHTS_FILE).use { LsecMlp.read(it) }
                isCustomModel = true
                android.util.Log.i("LSEC_NN", "Modelo entrenado en el teléfono cargado")
            } else {
                model = context.assets.open(FACTORY_WEIGHTS_ASSET).use { LsecMlp.read(it) }
                isCustomModel = false
                android.util.Log.i("LSEC_NN", "Modelo de fábrica cargado")
            }
        } catch (e: Exception) {
            android.util.Log.e("LSEC_NN", "No se pudo cargar el modelo", e)
            model = null
        }
    }

    fun getClassIndex(name: String): Int = CLASSES.indexOfFirst { it.equals(name.trim(), ignoreCase = true) }

    /** Reemplaza el modelo en uso por uno recién entrenado y lo guarda en el teléfono. */
    @Synchronized
    fun replaceWithTrainedModel(context: Context, trained: LsecMlp) {
        context.openFileOutput(CUSTOM_WEIGHTS_FILE, Context.MODE_PRIVATE).use { trained.write(it) }
        model = trained
        isCustomModel = true
    }

    /** Borra el modelo entrenado y vuelve al de fábrica. */
    @Synchronized
    fun resetToFactoryWeights(context: Context) {
        context.getFileStreamPath(CUSTOM_WEIGHTS_FILE)?.takeIf { it.exists() }?.delete()
        loadModel(context)
    }

    /** Seña más probable para los puntos de una o dos manos, y su probabilidad. */
    fun predict(h1: FloatArray, h2: FloatArray?): Pair<String, Float> {
        val current = model ?: return Pair("INICIALIZANDO IA...", 0.50f)
        val (index, probability) = current.predict(LsecFeatures.build(h1, h2))
        return Pair(CLASSES.getOrElse(index) { CLASSES[0] }, probability)
    }
}
