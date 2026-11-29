package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateFinderTest {
    private fun c(id: Long, name: String, phones: List<String> = emptyList(), emails: List<String> = emptyList()) =
        DuplicateFinder.Candidate(id, name, phones, emails)

    @Test fun mismoNombreSinTildes() {
        val groups = DuplicateFinder.find(listOf(c(1, "José Pérez"), c(2, "jose  perez"), c(3, "Ana")))
        assertEquals(listOf(listOf(1L, 2L)), groups.map { g -> g.map { it.id } })
    }

    @Test fun telefonoConPrefijoDistinto() {
        val groups = DuplicateFinder.find(listOf(c(1, "Mamá", listOf("+504 9988-7766")), c(2, "Madre", listOf("99887766"))))
        assertEquals(1, groups.size)
    }

    @Test fun unionTransitiva() {
        val groups = DuplicateFinder.find(
            listOf(
                c(1, "Luis", emails = listOf("luis@x.com")),
                c(2, "Luis Gómez", emails = listOf("LUIS@x.com"), phones = listOf("22334455")),
                c(3, "L. Gómez", phones = listOf("2233-4455")),
            ),
        )
        assertEquals(listOf(listOf(1L, 2L, 3L)), groups.map { g -> g.map { it.id }.sorted() })
    }

    @Test fun sinDuplicados() = assertTrue(DuplicateFinder.find(listOf(c(1, "Ana"), c(2, "Beto"))).isEmpty())
}
