package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Enrutado de códigos (ADR-0019) y reglas de «Mis números». */
class CodeRoutingTest {

    private val tigo = BuiltInCodes.of(OperatorRegistry.TIGO_HN) + BuiltInCodes.of(OperatorRegistry.GSM)

    @Test
    fun tigoMoneyEsFavoritoYVaPorElSistema() {
        val money = BuiltInCodes.all.single { it.id == "tigo_money" }
        assertEquals("*555#", money.code)
        assertEquals(OperatorRegistry.TIGO_HN, money.library)
        assertTrue(money.favorite)
        assertEquals(CodeIcon.Money, money.icon)
        assertEquals(CodeKind.Ussd, MmiClassifier.analyze(money.code).kind)
        // Menú interactivo: nunca por la API (que lo informaría como fallo).
        assertEquals(UssdRoute.System, CodeRouting.routeFor("*555#", tigo))
        assertEquals(CodePath.Telecom, CodeRouting.pathFor(CodeKind.Ussd, UssdRoute.System))
    }

    @Test
    fun soloLosCodigosDeRespuestaUnicaVanPorLaApi() {
        assertEquals(UssdRoute.InApp, CodeRouting.routeFor("*594#", tigo))
        assertEquals(UssdRoute.InApp, CodeRouting.routeFor("#594#", tigo))
        assertEquals(CodePath.UssdApi, CodeRouting.pathFor(CodeKind.Ussd, UssdRoute.InApp))
        // Saldo (puede ser menú) y códigos desconocidos escritos a mano: por el sistema.
        assertEquals(UssdRoute.System, CodeRouting.routeFor("#123#", tigo))
        assertEquals(UssdRoute.System, CodeRouting.routeFor("*999#", tigo))
        // Igualdad tras normalizar (espacios).
        assertEquals(UssdRoute.InApp, CodeRouting.routeFor(" *594# ", tigo))
    }

    @Test
    fun menusPorLaAppDeTelefonoDelFabricante() {
        // Activado: los menús y desconocidos se entregan a la app de Teléfono (Samsung)…
        assertEquals(UssdRoute.SystemApp, CodeRouting.routeFor("*555#", tigo, menusViaSystemApp = true))
        assertEquals(UssdRoute.SystemApp, CodeRouting.routeFor("*999#", tigo, menusViaSystemApp = true))
        assertEquals(CodePath.SystemDialerApp, CodeRouting.pathFor(CodeKind.Ussd, UssdRoute.SystemApp))
        // …pero los de respuesta única siguen mostrando la respuesta en Nexora.
        assertEquals(UssdRoute.InApp, CodeRouting.routeFor("*594#", tigo, menusViaSystemApp = true))
        // Los servicios suplementarios no cambian.
        assertEquals(CodePath.Telecom, CodeRouting.pathFor(CodeKind.Supplementary, UssdRoute.SystemApp))
    }

    @Test
    fun caminosPorTipo() {
        assertEquals(CodePath.Telecom, CodeRouting.pathFor(CodeKind.Supplementary, UssdRoute.InApp))
        assertEquals(CodePath.Telecom, CodeRouting.pathFor(CodeKind.ShortNumber, UssdRoute.InApp))
        assertEquals(CodePath.SecretCode, CodeRouting.pathFor(CodeKind.DialerSecret, UssdRoute.System))
        assertEquals(CodePath.SystemDialerOnly, CodeRouting.pathFor(CodeKind.DeviceInfo, UssdRoute.InApp))
        assertEquals(CodePath.Invalid, CodeRouting.pathFor(CodeKind.Invalid, UssdRoute.InApp))
        assertEquals(CodePath.Invalid, CodeRouting.pathFor(CodeKind.Empty, UssdRoute.System))
    }

    @Test
    fun guardadosAntiguosTomanElModoDeLosIntegrados() {
        // Línea de la versión anterior (12 campos, sin «inApp»).
        val f = '\u001F'
        val old = "v1$f\n" + listOf("tigo_numero", "tigo_hn", "Number", "Mi número", "", "*594#", "Number", "Indigo", "true", "false", "true", "x").joinToString(f.toString()) + "\n" +
            listOf("p_1", "personal", "Custom", "Mío", "", "*777#", "Code", "Slate", "false", "false", "false", "").joinToString(f.toString())
        val (codes, _) = ServiceCodeFormat.decode(old)!!
        assertTrue(codes.first { it.id == "tigo_numero" }.inApp)
        assertTrue(!codes.first { it.id == "p_1" }.inApp)
        // Al fusionar aparece Tigo Money como favorito para quien ya tenía la biblioteca guardada.
        val merged = ServiceCodeFormat.merge(codes, emptySet())
        assertTrue(merged.first { it.id == "tigo_money" }.favorite)
        // Y el campo nuevo se conserva de ida y vuelta.
        val again = ServiceCodeFormat.decode(ServiceCodeFormat.encode(merged, emptySet()))!!.first
        assertEquals(merged.map { it.inApp }, again.map { it.inApp })
    }

    @Test
    fun loGuardadoManda() {
        // Nada guardado: lo de la SIM.
        assertEquals(ShownNumber("+50493301482", NumberOrigin.Sim), SimNumbers.resolve(null, null, "+50493301482"))
        // Guardado a mano distinto de la SIM: se muestra el guardado y se avisa de lo que dice la SIM.
        val manual = SimNumbers.resolve("+50493301464", NumberOrigin.Manual, "+50493301482")!!
        assertEquals("+50493301464", manual.number)
        assertEquals(NumberOrigin.Manual, manual.origin)
        assertEquals("+50493301482", manual.simReports)
        // Mismo número escrito distinto: sin aviso.
        assertNull(SimNumbers.resolve("+50493301482", NumberOrigin.Operator, "93301482")!!.simReports)
        assertEquals(NumberOrigin.Operator, SimNumbers.resolve("+50493301482", NumberOrigin.Operator, null)!!.origin)
        // Guardados antiguos sin origen: a mano.
        assertEquals(NumberOrigin.Manual, SimNumbers.resolve("+50493301482", null, null)!!.origin)
        assertNull(SimNumbers.resolve("", null, ""))
    }

    @Test
    fun validaNumerosHondurenosEInternacionales() {
        assertEquals(NumberInput.Valid("+50493301482", "HN"), SimNumbers.parseInput("9330-1482"))
        assertEquals(NumberInput.Valid("+50493301482", "HN"), SimNumbers.parseInput("+504 9330 1482"))
        val es = SimNumbers.parseInput("+34 612 34 56 78")
        assertNotNull(es as? NumberInput.Valid)
        assertEquals("ES", (es as NumberInput.Valid).region)
        assertEquals(NumberInput.TooShort, SimNumbers.parseInput("9330"))
        assertEquals(NumberInput.Empty, SimNumbers.parseInput("  "))
        assertTrue(SimNumbers.parseInput("1234567890123456") !is NumberInput.Valid)
    }
}
