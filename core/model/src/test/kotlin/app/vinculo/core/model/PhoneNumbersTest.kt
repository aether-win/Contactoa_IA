package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {

    @Test
    fun hondurasPorDefectoYFormato() {
        assertEquals("HN", PhoneNumbers.DEFAULT_REGION)
        assertEquals(504, PhoneNumbers.callingCode("HN"))
        assertEquals("9964-3422", PhoneNumbers.formatAsYouType("HN", "99643422"))
        assertEquals("+50499643422", PhoneNumbers.toE164("99643422", "HN"))
        assertEquals("+504 9964-3422", PhoneNumbers.display("+50499643422"))
        assertEquals("🇭🇳", PhoneNumbers.flag("HN"))
    }

    @Test
    fun formatoMientrasSeEscribeNoCambiaDigitos() {
        listOf("HN" to "99643422", "MX" to "5512345678", "US" to "2025550123", "ES" to "612345678", "CO" to "3001234567", "AR" to "91123456789")
            .forEach { (region, digits) ->
                for (n in 1..digits.length) {
                    val partial = digits.take(n)
                    val formatted = PhoneNumbers.formatAsYouType(region, partial)
                    assertEquals("$region $partial", partial, formatted.filter(Char::isDigit))
                }
            }
        assertEquals("(202) 555-0123", PhoneNumbers.formatAsYouType("US", "2025550123"))
        assertEquals("612 34 56 78", PhoneNumbers.formatAsYouType("ES", "612345678"))
    }

    @Test
    fun mapeoDelCursor() {
        val f = PhoneNumbers.formatAsYouType("HN", "99643422") // 9964-3422
        assertEquals(4, PhoneNumbers.formattedOffset(f, 4))
        assertEquals(6, PhoneNumbers.formattedOffset(f, 5))
        assertEquals(9, PhoneNumbers.formattedOffset(f, 8))
        assertEquals(5, PhoneNumbers.digitsBefore(f, 6))
        assertEquals(0, PhoneNumbers.formattedOffset(f, 0))
    }

    @Test
    fun validacionReal() {
        assertTrue(PhoneNumbers.validate("HN", "99643422") is PhoneValidation.Valid)
        assertEquals(PhoneValidation.TooShort, PhoneNumbers.validate("HN", "9964"))
        assertEquals(PhoneValidation.Empty, PhoneNumbers.validate("HN", ""))
        // 8 dígitos posibles en Honduras pero «1» no es un inicio válido.
        assertEquals(PhoneValidation.Invalid, PhoneNumbers.validate("HN", "12345678"))
        assertTrue(PhoneNumbers.validate("HN", "9964342299") !is PhoneValidation.Valid)
        val mobile = PhoneNumbers.validate("HN", "99643422") as PhoneValidation.Valid
        assertEquals("+50499643422", mobile.e164)
        assertEquals(NumberKind.Mobile, mobile.kind)
    }

    @Test
    fun pegarConPrefijoDetectaElPais() {
        assertEquals(SplitNumber("HN", "99643422"), PhoneNumbers.detect("+504 9964-3422", "MX"))
        assertEquals(SplitNumber("ES", "612345678"), PhoneNumbers.detect("0034 612 34 56 78", "HN"))
        assertEquals(SplitNumber("HN", "99643422"), PhoneNumbers.detect("50499643422", "HN"))
        assertEquals("MX", PhoneNumbers.detect("+52 55 1234 5678", "HN")?.region)
        // Un número nacional válido no se reinterpreta.
        assertNull(PhoneNumbers.detect("9964 3422", "HN"))
    }

    @Test
    fun separarNumerosGuardados() {
        assertEquals(SplitNumber("HN", "99643422"), PhoneNumbers.split("+50499643422"))
        assertEquals(SplitNumber("HN", "99643422"), PhoneNumbers.split("9964-3422"))
        assertEquals("US", PhoneNumbers.split("+1 202 555 0123")?.region)
    }

    @Test
    fun mismoNumeroConDistintoFormato() {
        assertTrue(PhoneNumbers.same("+50499643422", "9964-3422"))
        assertTrue(PhoneNumbers.same("+504 9964 3422", "(504) 99643422".replace("(504) ", "+504")))
        assertFalse(PhoneNumbers.same("+50499643422", "+50499643423"))
    }

    @Test
    fun listaYBusquedaDePaises() {
        val all = PhoneNumbers.countries()
        assertTrue("hay más de 200 países: ${all.size}", all.size > 200)
        assertEquals(all.map { it.iso }.toSet().size, all.size)
        assertEquals("Honduras", PhoneNumbers.country("HN")?.name)
        assertEquals("MX", PhoneNumbers.search(all, "mexico").first().iso)
        assertEquals("MX", PhoneNumbers.search(all, "Méx").first().iso)
        assertEquals("HN", PhoneNumbers.search(all, "+504").first().iso)
        assertEquals("HN", PhoneNumbers.search(all, "hn").first().iso)
        assertTrue(PhoneNumbers.search(all, "1").any { it.iso == "US" })
        assertEquals("ES", PhoneNumbers.search(all, "34").first().iso)
        assertTrue(PhoneNumbers.search(all, "unidos").any { it.iso == "US" })
        // Orden alfabético en español: Islandia antes que Italia.
        val names = all.map { it.name }
        assertTrue(names.indexOf("Islandia") < names.indexOf("Italia"))
    }
}
