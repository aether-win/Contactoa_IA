package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceCodesTest {

    @Test
    fun clasificaLosCodigosDeLaBiblioteca() {
        assertEquals(CodeKind.Ussd, MmiClassifier.analyze("*594#").kind)
        assertEquals(CodeKind.Ussd, MmiClassifier.analyze("#594#").kind)
        assertEquals(CodeKind.Ussd, MmiClassifier.analyze("#123#").kind)
        assertEquals(CodeKind.Ussd, MmiClassifier.analyze("*129#").kind)
        assertEquals(CodeKind.Ussd, MmiClassifier.analyze("*120#").kind)
        assertEquals(CodeKind.ShortNumber, MmiClassifier.analyze("*611").kind)
        // Servicios suplementarios del estándar.
        assertEquals(CodeKind.Supplementary, MmiClassifier.analyze("*#21#").kind)
        assertEquals(CodeKind.Supplementary, MmiClassifier.analyze("##002#").kind)
        assertEquals(CodeKind.Supplementary, MmiClassifier.analyze("**21*99643422#").kind)
        assertEquals(CodeKind.Supplementary, MmiClassifier.analyze("*43#").kind)
        assertEquals(CodeKind.Supplementary, MmiClassifier.analyze("#31#").kind)
        // Todos los integrados tienen un tipo ejecutable.
        BuiltInCodes.all.forEach { c ->
            val kind = MmiClassifier.analyze(c.code).kind
            assertTrue("${c.id} ${c.code} → $kind", kind in setOf(CodeKind.Ussd, CodeKind.Supplementary, CodeKind.ShortNumber))
        }
    }

    @Test
    fun codigosDelEquipoYSecretos() {
        assertEquals(CodeKind.DeviceInfo, MmiClassifier.analyze("*#06#").kind)
        assertEquals(CodeKind.DialerSecret, MmiClassifier.analyze("*#*#4636#*#*").kind)
        assertEquals("4636", MmiClassifier.secretDigits("*#*#4636#*#*"))
    }

    @Test
    fun numerosYCodigosInvalidos() {
        assertEquals(CodeKind.PhoneNumber, MmiClassifier.analyze("9964-3422").kind)
        assertEquals(CodeKind.PhoneNumber, MmiClassifier.analyze("+504 9964 3422").kind)
        assertEquals(CodeKind.Empty, MmiClassifier.analyze("").kind)
        assertEquals(CodeProblem.BadCharacters, MmiClassifier.analyze("*12a#").problem)
        assertEquals(CodeProblem.MissingHash, MmiClassifier.analyze("*123*4").problem)
        assertEquals(CodeKind.Invalid, MmiClassifier.analyze("99#64").kind)
        assertEquals(CodeProblem.TooLong, MmiClassifier.analyze("*" + "1".repeat(200) + "#").problem)
        assertTrue(MmiClassifier.isCode("*594#"))
        assertFalse(MmiClassifier.isCode("99643422"))
        assertFalse(MmiClassifier.isCode("*611"))
    }

    @Test
    fun menusUssd() {
        assertTrue(MmiClassifier.looksLikeMenu("Mi Tigo\n1. Saldo\n2. Paquetigos\n3. Salir"))
        assertTrue(MmiClassifier.looksLikeMenu("1) Consultar\n2) Comprar"))
        assertFalse(MmiClassifier.looksLikeMenu("Tu número es 99643422"))
        assertFalse(MmiClassifier.looksLikeMenu("Saldo: L. 25.00. Vence el 12/05"))
    }

    @Test
    fun identificaOperadores() {
        assertEquals(OperatorRegistry.TIGO_HN, OperatorRegistry.identify("708", "02", null, "hn")?.key)
        assertEquals(OperatorRegistry.TIGO_HN, OperatorRegistry.identify("708", "002", "", null)?.key)
        assertEquals(OperatorRegistry.CLARO_HN, OperatorRegistry.identify("708", "001", "Claro", "hn")?.key)
        assertEquals(OperatorRegistry.CLARO_HN, OperatorRegistry.identify("708", "1", null, null)?.key)
        assertEquals("hondutel_hn", OperatorRegistry.identify("708", "30", null, null)?.key)
        // Sin MCC/MNC: por el nombre, solo si el país coincide.
        assertEquals(OperatorRegistry.TIGO_HN, OperatorRegistry.identify(null, null, "TIGO", "hn")?.key)
        assertNull(OperatorRegistry.identify(null, null, "Tigo", "gt"))
        // Tigo de otro país (Guatemala 704-02) no es Tigo Honduras.
        assertNull(OperatorRegistry.identify("704", "02", "Tigo", "gt"))
        assertNull(OperatorRegistry.identify("310", "260", "T-Mobile", "us"))
        assertNull(OperatorRegistry.identify(null, null, null, null))
    }

    @Test
    fun soloCodigosVerificadosYSinDuplicados() {
        val ids = BuiltInCodes.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        BuiltInCodes.all.forEach { assertTrue("${it.id} sin fuente", it.source.isNotBlank()) }
        assertEquals(setOf("*594#", "#594#", "*555#", "#123#", "*611"), BuiltInCodes.of(OperatorRegistry.TIGO_HN).map { it.code }.toSet())
        assertEquals(setOf("*129#", "*120#"), BuiltInCodes.of(OperatorRegistry.CLARO_HN).map { it.code }.toSet())
    }

    @Test
    fun guardarYLeerConservaTodo() {
        val custom = ServiceCode("p1", OperatorRegistry.PERSONAL, CodeCategory.Custom, "Mi código", "Con\nsalto y \u001F raro", "*777#",
            CodeIcon.Star, CodeColor.Rose, favorite = true, hidden = false)
        val list = BuiltInCodes.all.take(3).map { it.copy(hidden = true) } + custom
        val text = ServiceCodeFormat.encode(list, setOf("claro_saldo"))
        val (back, deleted) = ServiceCodeFormat.decode(text)!!
        assertEquals(setOf("claro_saldo"), deleted)
        assertEquals(list.size, back.size)
        assertEquals("Con salto y   raro", back.last().description)
        assertEquals(list.dropLast(1), back.dropLast(1))
        assertNull(ServiceCodeFormat.decode("basura"))
        // Al actualizar Nexora aparecen los integrados nuevos, pero no los que se borraron.
        val merged = ServiceCodeFormat.merge(back, deleted)
        assertTrue(merged.any { it.id == "claro_numero" })
        assertFalse(merged.any { it.id == "claro_saldo" })
        assertEquals(merged.map { it.id }.size, merged.map { it.id }.toSet().size)
    }

    @Test
    fun numeroEnLaRespuestaDelOperador() {
        assertEquals("+50499643422", UssdText.phoneNumber("Tu numero Tigo es 99643422", "HN"))
        assertEquals("+50433112233", UssdText.phoneNumber("Su número: 504-3311-2233. Gracias", "HN"))
        assertNull(UssdText.phoneNumber("Saldo L. 25.00 vence 12/05/2026", "HN"))
    }
}
