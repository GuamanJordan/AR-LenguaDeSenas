package com.espe.arlenguadesenas.vision

import java.io.File
import java.io.Writer
import kotlin.math.abs

/** Vector de 128 características a partir de los 21 puntos de una o dos manos. */
object LsecFeatures {
    const val SIZE = LsecMlp.INPUT_DIM

    fun build(h1: FloatArray, h2: FloatArray?): FloatArray {
        val feat = FloatArray(SIZE)
        System.arraycopy(h1, 0, feat, 0, minOf(h1.size, 63))
        if (h2 != null) {
            System.arraycopy(h2, 0, feat, 63, minOf(h2.size, 63))
            feat[126] = abs(h1[0] - h2[0]) // distancia horizontal entre muñecas
            feat[127] = abs(h1[1] - h2[1]) // distancia vertical entre muñecas
        }
        return feat
    }
}

/** Una grabación de 5 segundos de una seña: los cuadros con mano detectada. */
class SignRecording(
    val id: String,
    val gloss: String,
    val createdAt: Long,
    val frames: List<FloatArray>
)

/**
 * Guarda las grabaciones del modo Entrenar en una carpeta privada de la app, un archivo de texto
 * por grabación, para que no se pierdan al cerrar la app y se puedan reentrenar y exportar.
 * Solo usa java.io: se puede probar en la computadora sin Android.
 */
class LsecSampleStore(private val dir: File) {

    companion object {
        private const val HEADER = "LSEC-REC 1"
        private const val EXTENSION = ".lsrec"
    }

    init {
        dir.mkdirs()
    }

    fun save(gloss: String, frames: List<FloatArray>, createdAt: Long = System.currentTimeMillis()): SignRecording {
        require(frames.isNotEmpty()) { "La grabación no tiene cuadros" }
        var id = "rec_$createdAt"
        var suffix = 1
        while (File(dir, id + EXTENSION).exists()) id = "rec_${createdAt}_${suffix++}"

        val tmp = File(dir, "$id.tmp")
        tmp.bufferedWriter(Charsets.UTF_8).use { w ->
            w.write(HEADER); w.write("\n")
            w.write(gloss); w.write("\n")
            w.write(createdAt.toString()); w.write("\n")
            w.write(frames.size.toString()); w.write("\n")
            for (frame in frames) {
                w.write(frame.joinToString(","))
                w.write("\n")
            }
        }
        // Renombrar al final evita dejar archivos a medias si la app se cierra al guardar
        check(tmp.renameTo(File(dir, id + EXTENSION))) { "No se pudo guardar la grabación" }
        return SignRecording(id, gloss, createdAt, frames.map { it.copyOf() })
    }

    /** Todas las grabaciones válidas, de la más antigua a la más reciente. Ignora archivos dañados. */
    fun loadAll(): List<SignRecording> =
        (dir.listFiles { f -> f.name.endsWith(EXTENSION) } ?: emptyArray())
            .mapNotNull { read(it) }
            .sortedBy { it.createdAt }

    fun countsByGloss(): Map<String, Int> =
        (dir.listFiles { f -> f.name.endsWith(EXTENSION) } ?: emptyArray())
            .mapNotNull { file ->
                file.bufferedReader(Charsets.UTF_8).use { r ->
                    if (r.readLine() != HEADER) null else r.readLine()
                }
            }
            .groupingBy { it }
            .eachCount()

    fun delete(id: String): Boolean = File(dir, id + EXTENSION).delete()

    fun clear() {
        dir.listFiles { f -> f.name.endsWith(EXTENSION) }?.forEach { it.delete() }
    }

    /**
     * CSV con una fila por cuadro: recording_id, gloss, frame, f0…f127.
     * Es el formato que puede leer ai_engine para reentrenar en la computadora.
     */
    fun exportCsv(out: Writer, recordings: List<SignRecording> = loadAll()) {
        out.write("recording_id,gloss,frame")
        for (i in 0 until LsecFeatures.SIZE) out.write(",f$i")
        out.write("\n")
        for (rec in recordings) {
            val gloss = "\"" + rec.gloss.replace("\"", "\"\"") + "\""
            rec.frames.forEachIndexed { index, frame ->
                out.write("${rec.id},$gloss,$index,")
                out.write(frame.joinToString(","))
                out.write("\n")
            }
        }
        out.flush()
    }

    private fun read(file: File): SignRecording? = try {
        file.bufferedReader(Charsets.UTF_8).use { r ->
            if (r.readLine() != HEADER) return null
            val gloss = r.readLine() ?: return null
            val createdAt = r.readLine()?.toLong() ?: return null
            val count = r.readLine()?.toInt() ?: return null
            val frames = ArrayList<FloatArray>(count)
            repeat(count) {
                val values = r.readLine()?.split(',')?.map { it.toFloat() } ?: return null
                if (values.size != LsecFeatures.SIZE) return null
                frames.add(values.toFloatArray())
            }
            SignRecording(file.name.removeSuffix(EXTENSION), gloss, createdAt, frames)
        }
    } catch (_: Exception) {
        null
    }
}
