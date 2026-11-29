package app.vinculo.core.model

/**
 * Teclado telefónico: letras → dígitos (2 = abc, 3 = def…). Se usa en el marcador para
 * encontrar contactos escribiendo su nombre con el teclado numérico.
 * Movido desde :feature:phone a :core:model para poder probarlo sin Android.
 */
object T9 {
    private val map: Map<Char, Char> = buildMap {
        listOf("abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz").forEachIndexed { i, letters ->
            letters.forEach { put(it, '2' + i) }
        }
    }

    /** "José Ñ." → "56736": quita tildes, conserva dígitos y descarta espacios y símbolos. */
    fun encode(name: String): String =
        TextNormalizer.normalize(name).mapNotNull { ch -> if (ch in '0'..'9') ch else map[ch] }.joinToString("")
}
