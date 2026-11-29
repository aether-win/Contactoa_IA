package app.vinculo.core.model

import java.text.Normalizer

/** Utilidades de texto para búsqueda y agrupación alfabética. */
object TextNormalizer {
    private val diacritics = Regex("\\p{Mn}+")

    /** "Ñandú Pérez" -> "nandu perez". */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(diacritics, "")
            .lowercase()
            .trim()

    /** Letra A‑Z de la sección; '#' para números, símbolos o vacío. */
    fun sectionLetterOf(name: String): Char {
        val first = normalize(name).firstOrNull() ?: return '#'
        val upper = first.uppercaseChar()
        return if (upper in 'A'..'Z') upper else '#'
    }
}
