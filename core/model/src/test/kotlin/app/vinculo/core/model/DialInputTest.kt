package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Edición del número en el marcador con cursor. */
class DialInputTest {
    private fun typed(text: String) = text.fold(DialInput()) { acc, ch -> acc.insert(ch) }

    @Test fun escribirAlFinal() {
        val d = typed("9988")
        assertEquals("9988", d.text)
        assertEquals(4, d.cursor)
    }

    @Test fun corregirUnDigitoEnMedio() {
        // +50489801436 → el usuario toca tras el "8" central, borra y escribe "5".
        val d = DialInput.of("+50489801436").moveCursor(7).backspace().insert('5')
        // "+504898|01436": se borra el "8" anterior al cursor y se escribe "5" en su lugar.
        assertEquals("+50489501436", d.text)
        assertEquals(7, d.cursor)
    }

    @Test fun insertarAlPrincipioYEnMedio() {
        val d = DialInput.of("99887766").moveCursor(0).insert('2')
        assertEquals("299887766", d.text)
        assertEquals("2998877066", d.moveCursor(7).insert('0').text)
    }

    @Test fun borrarConCursorAlInicioNoHaceNada() = assertEquals(DialInput("123", 0), DialInput("123", 0).backspace())

    @Test fun masSoloAlPrincipio() {
        assertEquals("+504", DialInput().insert('+').insert('5').insert('0').insert('4').text)
        assertEquals("50", typed("50").insert('+').text)
        assertEquals("+504", DialInput.of("+504").moveCursor(0).insert('1').text) // nada antes del '+'
    }

    @Test fun cursorSeLimitaAlNumero() {
        assertEquals(3, DialInput.of("123").moveCursor(99).cursor)
        assertEquals(0, DialInput.of("123").moveCursor(-5).cursor)
    }

    @Test fun limiteDeLongitudYCaracteres() {
        assertEquals(DialInput.MAX_LENGTH, typed("9".repeat(40)).text.length)
        assertEquals("12", typed("1a2").text)
        assertEquals("*#06#", typed("*#06#").text)
    }

    @Test fun pegarDejaElCursorAlFinal() {
        val d = DialInput.of("+504 9988-7766")
        assertEquals("+50499887766", d.text)
        assertEquals(12, d.cursor)
    }
}
