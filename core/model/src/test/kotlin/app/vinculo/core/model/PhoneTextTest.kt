package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Números copiados desde otras apps y comparación de números. */
class PhoneTextTest {
    @Test fun numeroDeWhatsApp() = assertEquals("+50499887766", PhoneText.extractDialable("+504 9988-7766"))

    @Test fun numeroDentroDeUnTexto() =
        assertEquals("+50499887766", PhoneText.extractDialable("Hola, mi número nuevo es +504 9988-7766, guárdalo"))

    @Test fun formatosVarios() {
        assertEquals("15551234567", PhoneText.extractDialable("1 (555) 123-4567"))
        assertEquals("22334455", PhoneText.extractDialable("2233.4455"))
        assertEquals("+50499887766", PhoneText.extractDialable("+504 9988 7766"))
        assertEquals("*611#", PhoneText.extractDialable("Marca *611# para saldo"))
    }

    @Test fun sinNumero() {
        assertNull(PhoneText.extractDialable(null))
        assertNull(PhoneText.extractDialable(""))
        assertNull(PhoneText.extractDialable("Hola, ¿cómo estás?"))
        assertNull(PhoneText.extractDialable("12")) // demasiado corto
        assertFalse(PhoneText.looksDialable("solo texto"))
    }

    @Test fun limitaLongitud() = assertEquals(32, PhoneText.extractDialable("9".repeat(40))!!.length)

    @Test fun mismoNumeroConDistintoFormato() {
        assertTrue(PhoneText.sameNumber("+504 9988-7766", "99887766"))
        assertTrue(PhoneText.sameNumber("(504) 9988 7766", "+50499887766"))
        assertTrue(PhoneText.sameNumber("123-4567", "1234567"))
        assertFalse(PhoneText.sameNumber("+504 9988-7766", "+504 9988-7767"))
        assertFalse(PhoneText.sameNumber("911", "1911"))
        assertFalse(PhoneText.sameNumber("12", "12"))
    }

    @Test fun limpiarEntrada() {
        assertEquals("+50499887766", PhoneText.sanitize("+504 9988-7766"))
        assertEquals("50499", PhoneText.sanitize("50+4a99"))
        assertEquals("*#06#", PhoneText.sanitize("*#06#"))
    }
}
