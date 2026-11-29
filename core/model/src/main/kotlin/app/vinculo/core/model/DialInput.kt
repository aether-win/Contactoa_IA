package app.vinculo.core.model

/**
 * Número que se está marcando, con la posición del cursor. Permite corregir un dígito
 * en medio del número en lugar de borrarlo todo desde el final. Kotlin puro y probado.
 */
data class DialInput(val text: String = "", val cursor: Int = text.length) {
    init {
        require(cursor in 0..text.length) { "Cursor fuera del número" }
    }

    /** Escribe [ch] en la posición del cursor. El '+' solo se admite al principio. */
    fun insert(ch: Char): DialInput {
        if (text.length >= MAX_LENGTH) return this
        if (ch !in ALLOWED) return this
        if (ch == '+' && (cursor != 0 || text.startsWith('+'))) return this
        if (cursor == 0 && text.startsWith('+') && ch != '+') return this // nada antes del '+'
        return DialInput(text.substring(0, cursor) + ch + text.substring(cursor), cursor + 1)
    }

    /** Borra el carácter anterior al cursor (como la tecla de borrar de un teclado). */
    fun backspace(): DialInput =
        if (cursor == 0) this else DialInput(text.removeRange(cursor - 1, cursor), cursor - 1)

    /** Coloca el cursor (por ejemplo, donde el usuario tocó el número). */
    fun moveCursor(position: Int): DialInput = copy(cursor = position.coerceIn(0, text.length))

    companion object {
        const val MAX_LENGTH = 32
        private const val ALLOWED = "0123456789+*#"

        /** Número completo nuevo (pegado o elegido): limpio y con el cursor al final. */
        fun of(text: String): DialInput = PhoneText.sanitize(text, MAX_LENGTH).let { DialInput(it, it.length) }
    }
}
