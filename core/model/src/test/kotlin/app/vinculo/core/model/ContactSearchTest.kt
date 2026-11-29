package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ContactSearchTest {
    private fun contact(id: Long, name: String, phone: String? = null) =
        ContactSummary(id, "k$id", name, null, false, phone)

    private val sample = listOf(
        contact(1, "José Pérez", "+504 9988-7766"),
        contact(2, "María López"),
        contact(3, "Ñandú Martínez", "2233 4455"),
    )

    @Test fun consultaVaciaDevuelveTodo() =
        assertEquals(3, ContactSearch.filter(sample, "  ").size)

    @Test fun ignoraTildesYMayusculas() =
        assertEquals(listOf(1L), ContactSearch.filter(sample, "jose PEREZ").map { it.id })

    @Test fun palabrasEnCualquierOrden() =
        assertEquals(listOf(2L), ContactSearch.filter(sample, "lopez maria").map { it.id })

    @Test fun buscaPorDigitosDelTelefono() =
        assertEquals(listOf(1L), ContactSearch.filter(sample, "9988").map { it.id })

    @Test fun letraDeSeccion() {
        assertEquals('N', TextNormalizer.sectionLetterOf("Ñandú"))
        assertEquals('#', TextNormalizer.sectionLetterOf("+504"))
        assertEquals('#', TextNormalizer.sectionLetterOf(""))
    }
}
