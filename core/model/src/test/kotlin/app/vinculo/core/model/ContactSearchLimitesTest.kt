package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Casos límite de la búsqueda de contactos. */
class ContactSearchLimitesTest {
    private fun contact(id: Long, name: String, phone: String? = null) =
        ContactSummary(id, "k$id", name, null, false, phone)

    private val sample = listOf(
        contact(1, "Ángel Núñez", "+504 9988-7766"),
        contact(2, "ANA maría Zúniga"),
        contact(3, "Oficina 2", "2233-4455"),
        contact(4, "😀 Emoji Ñoño"),
    )

    private fun ids(query: String) = ContactSearch.filter(sample, query).map { it.id }

    @Test fun mayusculasYTildesEnLaConsulta() = assertEquals(listOf(1L), ids("ÁNGEL nunez"))

    @Test fun tabuladoresYEspaciosMultiplesSeparanPalabras() {
        assertEquals(listOf(2L), ids("ana\tzuniga"))
        assertEquals(listOf(2L), ids("  maria    ana  "))
        assertEquals(listOf(2L), ids("ana maria")) // espacio duro (pegado desde otra app)
    }

    @Test fun consultaVaciaOSoloEspaciosDevuelveTodo() {
        assertEquals(4, ids("").size)
        assertEquals(4, ids(" \t \n").size)
    }

    @Test fun listaVaciaNoFalla() = assertTrue(ContactSearch.filter(emptyList(), "ana").isEmpty())

    @Test fun soloSimbolosNoCoincideConNada() = assertTrue(ids("+-()").isEmpty())

    @Test fun numeroConFormatoBuscaPorDigitos() = assertEquals(listOf(1L), ids("(504) 9988"))

    @Test fun menosDeTresDigitosNoBuscaPorTelefono() {
        // "22" no basta para buscar por teléfono; "2" sí aparece en el nombre "Oficina 2".
        assertTrue(ids("22").isEmpty())
        assertEquals(listOf(3L), ids("oficina 2"))
    }

    @Test fun nombresConEmojiYEnie() = assertEquals(listOf(4L), ids("nono"))

    @Test fun entradaGrandeEsRapida() {
        val big = (1..20_000).map { contact(it.toLong(), "Persona Número $it", "+504 ${10_000_000 + it}") }
        val start = System.nanoTime()
        val result = ContactSearch.filter(big, "numero 1999")
        val millis = (System.nanoTime() - start) / 1_000_000
        assertTrue("debe encontrar al contacto 1999", result.any { it.id == 1999L })
        assertTrue("búsqueda lenta: $millis ms", millis < 2_000)
    }

    @Test fun consultaMuyLargaNoFalla() = assertTrue(ids("a".repeat(10_000)).isEmpty())

    @Test fun letraDeSeccionConMinusculasYTildes() {
        assertEquals('A', TextNormalizer.sectionLetterOf("ángel"))
        assertEquals('#', TextNormalizer.sectionLetterOf("😀 Emoji"))
        assertEquals('#', TextNormalizer.sectionLetterOf("   "))
    }
}
