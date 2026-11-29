package app.vinculo.core.model

/**
 * Utilidades para números de teléfono escritos o copiados (portapapeles, WhatsApp, correos…).
 * Kotlin puro y probado en la JVM.
 */
object PhoneText {
    /** Caracteres que acepta el marcador. */
    private const val DIALABLE = "0123456789+*#"

    /**
     * Saca un número marcable de un texto copiado. Busca el primer tramo con aspecto de número
     * (al menos 3 dígitos, con espacios, guiones, puntos o paréntesis) y devuelve solo los
     * caracteres marcables: "Mi número es +504 9988-7766, llámame" → "+50499887766".
     * Devuelve null si no hay ningún número.
     */
    fun extractDialable(text: String?, maxLength: Int = 32): String? {
        if (text.isNullOrBlank()) return null
        val clean = text.replace(' ', ' ')
        val match = Regex("""[+*#]?[\d(][\d\s().\-*#/]{1,40}\d[#]?""").findAll(clean)
            .map { it.value }
            .firstOrNull { candidate -> candidate.count(Char::isDigit) >= 3 }
            ?: return null
        val dialable = buildString {
            match.forEachIndexed { i, ch ->
                when {
                    ch.isDigit() -> append(ch)
                    ch == '+' && i == 0 -> append(ch)
                    ch == '*' || ch == '#' -> append(ch)
                }
            }
        }
        return dialable.take(maxLength).ifEmpty { null }
    }

    /** Solo dígitos, para comparar números con distinto formato. */
    fun digits(number: String): String = number.filter { it in '0'..'9' }

    /**
     * true si dos números son el mismo aunque cambie el formato o el prefijo de país:
     * se comparan los últimos 8 dígitos (o todos, si alguno tiene menos de 8).
     */
    fun sameNumber(a: String, b: String): Boolean {
        val x = digits(a)
        val y = digits(b)
        if (x.length < 3 || y.length < 3) return false
        val n = minOf(8, x.length, y.length)
        return x.takeLast(n) == y.takeLast(n) && (minOf(x.length, y.length) >= 7 || x == y)
    }

    /** true si [text] tiene pinta de contener un número (para mostrar «Pegar»). */
    fun looksDialable(text: String?): Boolean = extractDialable(text) != null

    /** Deja solo caracteres marcables (para lo que el usuario teclea o pega en el campo). */
    fun sanitize(input: String, maxLength: Int = 32): String =
        input.filterIndexed { i, ch -> ch in DIALABLE && (ch != '+' || i == 0) }.take(maxLength)
}
