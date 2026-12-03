package com.espe.arlenguadesenas.domain.model

import java.text.Normalizer

/** Una seña del vocabulario del MVP. [gloss] es el nombre canónico que usan IA, UI y avatar. */
data class LsecSign(
    val gloss: String,
    val spanish: String,
    val category: String,
    val aliases: List<String> = emptyList()
)

/** Resultado de convertir una frase en señas. */
data class PhraseTranslation(
    val signs: List<LsecSign>,
    val unknownWords: List<String>
)

/**
 * Lista única de señas del MVP (la misma que reconoce el clasificador).
 * Para ampliar el vocabulario se agrega una entrada aquí y su animación en el avatar.
 */
object LsecVocabulary {

    val signs: List<LsecSign> = listOf(
        LsecSign("HOLA", "Hola", "Saludos", listOf("saludo", "buenas")),
        LsecSign("BUENOS DÍAS", "Buenos días", "Saludos", listOf("bueno dia")),
        LsecSign("BUENAS TARDES", "Buenas tardes", "Saludos", listOf("bueno tarde")),
        LsecSign("BUENAS NOCHES", "Buenas noches", "Saludos", listOf("bueno noche")),
        LsecSign("CHAO", "Chao / Adiós", "Saludos", listOf("adios", "chau", "hasta luego")),
        LsecSign("¿CÓMO ESTÁS?", "¿Cómo estás?", "Preguntas", listOf("como estas", "como esta", "como tu")),
        LsecSign("MUCHO GUSTO", "Mucho gusto", "Cortesía", listOf("encantado", "encantada")),
        LsecSign("GRACIAS", "Gracias", "Cortesía", listOf("muchas gracias", "gracias mucho")),
        LsecSign("POR FAVOR", "Por favor", "Cortesía", listOf("por-favor")),
        LsecSign("DE NADA", "De nada", "Cortesía", listOf("de-nada")),
        LsecSign("AYUDA", "Ayuda / Auxilio", "Emergencia", listOf("ayudar", "ayudame", "auxilio", "socorro")),
        LsecSign("SÍ", "Sí", "Respuestas", listOf("afirmacion")),
        LsecSign("NO", "No", "Respuestas", listOf("negacion")),
        LsecSign("TE QUIERO", "Te quiero", "Afecto", listOf("amor", "quiero"))
    )

    /** Palabras que se omiten al traducir una frase (no tienen seña propia). */
    private val stopwords = setOf(
        "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "a", "al",
        "en", "por", "para", "con", "sin", "sobre", "que", "y", "e", "o", "u", "me", "mi", "se"
    )

    /** Texto en minúsculas, sin tildes ni signos, con espacios simples. */
    fun normalize(text: String): String {
        val noAccents = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return noAccents.lowercase()
            .replace(Regex("[^a-z0-9ñ\\s-]"), " ")
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private val index: Map<String, LsecSign> by lazy {
        val map = LinkedHashMap<String, LsecSign>()
        for (sign in signs) {
            map[normalize(sign.gloss)] = sign
            map[normalize(sign.spanish)] = sign
        }
        // Los alias no pisan nombres propios de otras señas.
        for (sign in signs) {
            for (alias in sign.aliases) map.putIfAbsent(normalize(alias), sign)
        }
        map
    }

    private val maxWords: Int by lazy { index.keys.maxOf { it.split(" ").size } }

    /** Busca una seña por coincidencia exacta del texto completo (sin tildes ni mayúsculas). */
    fun find(text: String): LsecSign? = index[normalize(text)]

    /** Convierte una frase en una secuencia de señas, tomando primero las expresiones más largas. */
    fun translate(phrase: String): PhraseTranslation {
        val words = normalize(phrase).split(" ").filter { it.isNotEmpty() }
        val found = mutableListOf<LsecSign>()
        val unknown = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            var matched = false
            val longest = minOf(maxWords, words.size - i)
            for (len in longest downTo 1) {
                val sign = index[words.subList(i, i + len).joinToString(" ")]
                if (sign != null) {
                    found.add(sign)
                    i += len
                    matched = true
                    break
                }
            }
            if (!matched) {
                if (words[i] !in stopwords) unknown.add(words[i])
                i++
            }
        }
        return PhraseTranslation(found, unknown)
    }
}
