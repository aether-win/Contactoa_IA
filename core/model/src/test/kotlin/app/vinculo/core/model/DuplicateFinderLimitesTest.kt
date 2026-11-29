package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Casos límite de la detección de duplicados (solo sugiere: nunca une ni borra por sí sola). */
class DuplicateFinderLimitesTest {
    private fun c(id: Long, name: String, phones: List<String> = emptyList(), emails: List<String> = emptyList()) =
        DuplicateFinder.Candidate(id, name, phones, emails)

    private fun groups(vararg list: DuplicateFinder.Candidate) =
        DuplicateFinder.find(list.toList()).map { g -> g.map { it.id }.sorted() }

    @Test fun vacioOUnSoloContacto() {
        assertTrue(DuplicateFinder.find(emptyList()).isEmpty())
        assertTrue(DuplicateFinder.find(listOf(c(1, "Ana", listOf("99887766")))).isEmpty())
    }

    @Test fun numeroLocalDeSieteDigitosConYSinPrefijo() =
        assertEquals(listOf(listOf(1L, 2L)), groups(c(1, "Tienda", listOf("123-4567")), c(2, "Almacén", listOf("+1 (555) 123-4567"))))

    @Test fun formatosEquivalentesDelMismoNumero() =
        assertEquals(
            listOf(listOf(1L, 2L, 3L)),
            groups(c(1, "A1", listOf("+504 9988-7766")), c(2, "B2", listOf("(504) 99 88 77 66")), c(3, "C3", listOf("00504-9988.7766"))),
        )

    @Test fun numerosDistintosConMismosSieteFinalesNoSeUnen() =
        // Ambos tienen 8 dígitos o más: se comparan los 8 últimos, que son distintos.
        assertTrue(groups(c(1, "Uno", listOf("+504 2233-4455")), c(2, "Dos", listOf("+504 9233-4455"))).isEmpty())

    @Test fun numerosCortosNoSeComparan() =
        assertTrue(groups(c(1, "Emergencias", listOf("911")), c(2, "Policía", listOf("911")), c(3, "Saldo", listOf("*611#"))).isEmpty())

    @Test fun nombresMuyCortosNoSeComparan() = assertTrue(groups(c(1, "Al"), c(2, "al")).isEmpty())

    @Test fun nombreSoloConSimbolosNoSeCompara() = assertTrue(groups(c(1, "..."), c(2, "---")).isEmpty())

    @Test fun nombreConPuntuacionYEspaciosDistintos() =
        assertEquals(listOf(listOf(1L, 2L)), groups(c(1, "María-José Pérez"), c(2, "maria jose  perez")))

    @Test fun nombresParecidosPeroDistintosNoSeUnen() =
        assertTrue(groups(c(1, "Juan Pérez"), c(2, "Juana Pérez"), c(3, "Juan Perea")).isEmpty())

    @Test fun correoIgnoraMayusculasYEspacios() =
        assertEquals(listOf(listOf(1L, 2L)), groups(c(1, "Uno", emails = listOf(" Ana@Ejemplo.HN ")), c(2, "Dos", emails = listOf("ana@ejemplo.hn"))))

    @Test fun textoSinArrobaNoCuentaComoCorreo() =
        assertTrue(groups(c(1, "Uno", emails = listOf("sin correo")), c(2, "Dos", emails = listOf("sin correo"))).isEmpty())

    @Test fun registrosDeDistintasCuentasConElMismoTelefono() {
        // En la app, cada candidato es un contacto agregado; sus cuentas (Google, teléfono, SIM)
        // no influyen: la coincidencia es por datos.
        val result = groups(
            c(10, "Mamá", listOf("+504 3344-5566")),
            c(20, "Madre (SIM)", listOf("33445566")),
            c(30, "Otra persona", listOf("+504 3344-5567")),
        )
        assertEquals(listOf(listOf(10L, 20L)), result)
    }

    @Test fun muchosContactosSinDuplicadosEsRapido() {
        val list = (1..20_000).map { c(it.toLong(), "Persona $it", listOf("+504 ${20_000_000 + it}")) }
        val start = System.nanoTime()
        assertTrue(DuplicateFinder.find(list).isEmpty())
        assertTrue((System.nanoTime() - start) / 1_000_000 < 3_000)
    }
}
