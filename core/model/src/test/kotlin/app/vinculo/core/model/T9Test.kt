package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Codificación T9 del marcador. */
class T9Test {
    @Test fun letrasADigitos() {
        assertEquals("2", T9.encode("a"))
        assertEquals("22233344455566677778889999", T9.encode("abcdefghijklmnopqrstuvwxyz"))
    }

    @Test fun ignoraTildesMayusculasYEspacios() {
        assertEquals("5673", T9.encode("José"))
        assertEquals("62638", T9.encode("Ñandú"))
        assertEquals("26262742", T9.encode("ANA  María"))
    }

    @Test fun conservaDigitosYDescartaSimbolos() {
        assertEquals("63424622", T9.encode("Oficina 2"))
        assertEquals("", T9.encode("😀 +-()"))
        assertEquals("", T9.encode(""))
    }

    @Test fun buscarPorPrefijoDelNombre() = assertTrue(T9.encode("Mamá").startsWith("626"))
}
