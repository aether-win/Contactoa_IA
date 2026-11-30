package app.vinculo

import android.Manifest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.compose.ui.test.assertTextContains
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import app.vinculo.feature.settings.MyNumbersScreen
import app.vinculo.core.model.UssdRoute
import app.vinculo.core.model.NumberOrigin
import app.vinculo.core.data.AppSettings
import app.vinculo.core.calls.CodeError
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.Box
import android.content.ContentValues
import android.provider.Telephony
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import app.vinculo.core.calls.CodeOutcome
import app.vinculo.core.calls.CodeRunner
import app.vinculo.core.data.ServiceCodeStore
import app.vinculo.core.data.SimLine
import app.vinculo.core.designsystem.theme.VinculoTheme
import app.vinculo.core.messaging.MarkAllReadResult
import app.vinculo.core.messaging.role.SmsRole
import app.vinculo.core.model.BuiltInCodes
import app.vinculo.core.model.OperatorRegistry
import app.vinculo.core.model.ServiceCodeFormat
import app.vinculo.feature.messaging.conversations.ConversationsScreen
import app.vinculo.feature.messaging.conversations.ConversationsUiState
import app.vinculo.feature.phone.CallLogRepository
import app.vinculo.feature.phone.PhoneRoute
import app.vinculo.feature.phone.PhoneViewModel
import app.vinculo.feature.settings.ServiceCodesRoute
import app.vinculo.feature.settings.ServiceCodesViewModel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import app.vinculo.feature.settings.R as SettingsR

/**
 * Códigos del operador: panel del marcador, ajustes (crear, editar, ordenar, ocultar, borrar,
 * restaurar y persistencia), motor MMI/USSD en el emulador y «Marcar todos como leídos».
 */
@RunWith(AndroidJUnit4::class)
class CodigosTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val permisos: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CALL_LOG,
    )

    private val context get() = compose.activity
    private val container get() = (context.application as VinculoApp).container
    private val store get() = ServiceCodeStore.get(context)

    private fun esperarCodigos(predicado: () -> Boolean) {
        val limite = System.currentTimeMillis() + 5_000
        while (!predicado() && System.currentTimeMillis() < limite) Thread.sleep(50)
        assertTrue("el almacén de códigos no reflejó el cambio", predicado())
    }

    @After
    fun restaurar() {
        // Deja las bibliotecas como venían y borra los códigos de prueba.
        OperatorRegistry.libraries.forEach { store.restoreDefaults(it) }
        store.codes.value.filter { !it.builtIn && it.name.startsWith("Prueba") }.forEach { store.delete(it.id) }
        Thread.sleep(300)
    }

    private val simTigo = SimLine(
        slot = 0, subscriptionId = 1, name = "SIM 1", carrier = "Tigo", detectedNumber = "", color = 0,
        mcc = "708", mnc = "02", countryIso = "hn", operator = OperatorRegistry.byKey(OperatorRegistry.TIGO_HN),
    )

    private fun phoneViewModel() = PhoneViewModel(
        container.contactsRepository,
        CallLogRepository(context.contentResolver, container.messaging.lookup),
        container.settingsRepository,
        sims = flowOf(listOf(simTigo)),
        codes = flowOf(BuiltInCodes.all),
    )

    /** Abrir el panel, desplazarse, elegir: el código queda escrito y NO se ejecuta. */
    @Test
    fun panelInsertaElCodigoSinEjecutarlo() {
        var gestionar = 0
        compose.setContent { VinculoTheme(darkTheme = true, amoled = true) { PhoneRoute(phoneViewModel(), {}, {}, onManageCodes = { gestionar++ }) } }
        compose.onNodeWithTag("boton_codigos").performClick()
        compose.onNodeWithTag("panel_codigos").assertIsDisplayed()
        // Desplazamiento hasta un código GSM del final de la lista y vuelta a uno de Tigo.
        compose.onNodeWithTag("lista_codigos").performScrollToNode(hasTestTag("codigo_gsm_id"))
        compose.onNodeWithTag("codigo_gsm_id").assertIsDisplayed()
        compose.onNodeWithTag("lista_codigos").performScrollToNode(hasTestTag("codigo_tigo_saldo"))
        compose.onNodeWithTag("codigo_tigo_saldo").performClick()
        compose.waitUntil(3_000) { compose.onAllNodes(hasTestTag("panel_codigos")).fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(3_000) { compose.onAllNodes(hasText("#123#")).fetchSemanticsNodes().isNotEmpty() }
        // Nada se envió: no aparece la hoja de ejecución.
        assertTrue(compose.onAllNodes(hasTestTag("hoja_codigo")).fetchSemanticsNodes().isEmpty())
        assertEquals(0, gestionar)
    }

    /** Tocar fuera del panel lo cierra y no escribe ninguna tecla. */
    @Test
    fun tocarFueraCierraElPanel() {
        val vm = phoneViewModel()
        compose.setContent { VinculoTheme(darkTheme = true) { PhoneRoute(vm, {}, {}) } }
        compose.onNodeWithTag("boton_codigos").performClick()
        compose.onNodeWithTag("panel_codigos").assertIsDisplayed()
        // Toque fuera del panel: en el margen lateral izquierdo (el panel deja 16 dp a cada lado),
        // a media altura, encima del teclado.
        compose.onNodeWithTag("fuera_panel").performTouchInput { click(Offset(4f, centerY)) }
        compose.waitUntil(3_000) { compose.onAllNodes(hasTestTag("panel_codigos")).fetchSemanticsNodes().isEmpty() }
        assertEquals("", vm.dialer.value.number)
    }

    /** Ajustes: crear, editar, favorito, ocultar, mover, borrar y restaurar; todo persiste en disco. */
    @Test
    fun ajustesCrudYPersistencia() {
        val vm = ServiceCodesViewModel(store, container.settingsRepository, flowOf(listOf(simTigo)))
        compose.setContent { VinculoTheme(darkTheme = true) { ServiceCodesRoute(vm, onBack = {}) } }
        compose.onNodeWithText(context.getString(SettingsR.string.sc_title)).assertIsDisplayed()

        // Crear
        compose.onNodeWithTag("anadir_codigo").performClick()
        compose.onNodeWithTag("editor_nombre").performTextReplacement("Prueba saldo")
        compose.onNodeWithTag("editor_codigo").performTextReplacement("*999#")
        compose.onNodeWithTag("editor_guardar").performScrollTo().performClick()
        esperarCodigos { store.codes.value.any { it.name == "Prueba saldo" && it.code == "*999#" && it.library == OperatorRegistry.TIGO_HN } }
        val nuevo = store.codes.value.first { it.name == "Prueba saldo" }

        // Editar
        compose.onNodeWithTag("lista_gestion").performScrollToNode(hasTestTag("gestion_" + nuevo.id))
        compose.onNodeWithTag("gestion_" + nuevo.id).performClick()
        compose.onNodeWithTag("editor_nombre").performTextReplacement("Prueba saldo 2")
        compose.onNodeWithTag("editor_guardar").performScrollTo().performClick()
        esperarCodigos { store.codes.value.any { it.id == nuevo.id && it.name == "Prueba saldo 2" } }

        // Favorito, ocultar, subir
        store.setFavorite(nuevo.id, true)
        store.setHidden("tigo_atencion", true)
        val antes = store.codes.value.filter { it.library == OperatorRegistry.TIGO_HN }.indexOfFirst { it.id == nuevo.id }
        store.move(nuevo.id, -1)
        esperarCodigos {
            val tigo = store.codes.value.filter { it.library == OperatorRegistry.TIGO_HN }
            tigo.indexOfFirst { it.id == nuevo.id } == antes - 1 && tigo.first { it.id == nuevo.id }.favorite &&
                tigo.first { it.id == "tigo_atencion" }.hidden
        }

        // Persistencia: el archivo contiene el estado actual.
        val archivo = File(context.filesDir, "codigos_servicio.txt")
        esperarCodigos { archivo.exists() && ServiceCodeFormat.decode(archivo.readText())?.first?.any { it.id == nuevo.id && it.favorite } == true }

        // Borrar uno integrado y restaurar: vuelve, sin ocultar, y el propio se conserva.
        store.delete("tigo_saldo")
        esperarCodigos { store.codes.value.none { it.id == "tigo_saldo" } }
        store.restoreDefaults(OperatorRegistry.TIGO_HN)
        esperarCodigos {
            store.codes.value.any { it.id == "tigo_saldo" } && store.codes.value.first { it.id == "tigo_atencion" }.hidden.not() &&
                store.codes.value.any { it.id == nuevo.id }
        }

        // Borrar el propio
        store.delete(nuevo.id)
        esperarCodigos { store.codes.value.none { it.id == nuevo.id } }
    }

    /**
     * Motor real en el emulador (sin operador real). Se registra lo que contestó Android, sin
     * suponer nada; solo se exige coherencia: una «respuesta» siempre trae texto.
     */
    @Test
    fun motorUssdRegistraElResultadoReal() = runBlocking {
        val numero = CodeRunner.run(context, "*594#", null, UssdRoute.InApp)
        Log.i("NexoraDiagnostico", "USSD *594# por la API en emulador -> $numero")
        if (numero is CodeOutcome.Response) assertTrue(numero.text.isNotBlank())
        Thread.sleep(3_100) // fuera de la ventana anti-duplicados
        val money = CodeRunner.run(context, "*555#", null, UssdRoute.System)
        Log.i("NexoraDiagnostico", "USSD *555# por el sistema en emulador -> $money")
        // Doble pulsación: el mismo código otra vez enseguida no se envía.
        val doble = CodeRunner.run(context, "*555#", null, UssdRoute.System)
        Log.i("NexoraDiagnostico", "*555# repetido al instante -> $doble")
        assertTrue("se duplicó el envío: $doble", doble is CodeOutcome.Failed && doble.error == CodeError.Busy)
        val mmi = CodeRunner.run(context, "*#21#", null)
        Log.i("NexoraDiagnostico", "MMI *#21# en emulador -> $mmi")
        // *#06# (IMEI) siempre se deriva: Android no deja leerlo a otras apps.
        val imei = CodeRunner.run(context, "*#06#", null)
        assertTrue(imei is CodeOutcome.Failed && imei.error == CodeError.Restricted)
        // Código mal formado: no se envía nada.
        val invalido = CodeRunner.run(context, "*12a#", null)
        assertTrue(invalido is CodeOutcome.Failed && invalido.error in setOf(CodeError.Invalid, CodeError.MissingHash))
        val sinAlmohadilla = CodeRunner.run(context, "*594", null, UssdRoute.InApp)
        Log.i("NexoraDiagnostico", "*594 sin # -> $sinAlmohadilla")
        cerrarAvisosDelSistema()
        // Entrega a la app de Teléfono del sistema (la opción para Samsung): se entrega, nunca
        // se da por respondido, y queda en el registro de envíos.
        Thread.sleep(3_100)
        val entrega = CodeRunner.run(context, "*555#", null, UssdRoute.SystemApp)
        Log.i("NexoraDiagnostico", "*555# a la app de Teléfono (${CodeRunner.systemDialerLabel(context)}) -> $entrega")
        assertTrue("resultado: $entrega", entrega is CodeOutcome.HandedOff)
        val registro = app.vinculo.core.calls.CodeLog.entries(context)
        Log.i("NexoraDiagnostico", "Registro: ${registro.take(3)}")
        assertTrue(registro.first().contains("*555#"))
        cerrarAvisosDelSistema()
    }

    /** Los códigos enviados por el sistema abren su aviso USSD/MMI: se cierra para no tapar otras pruebas. */
    private fun cerrarAvisosDelSistema() {
        val device = UiDevice.getInstance(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation())
        repeat(2) {
            Thread.sleep(1_500)
            device.findObject(By.text(java.util.regex.Pattern.compile("(?i)(OK|Aceptar|Cerrar|Cancel|Cancelar|Dismiss)")))?.click()
        }
        // Vuelve a poner delante la pantalla de prueba (sin «atrás», que la cerraría).
        context.startActivity(
            android.content.Intent(context, context::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        Thread.sleep(1_000)
    }

    /** Tigo Money aparece en Favoritos con Tigo y al elegirlo se escribe *555# sin enviarse. */
    @Test
    fun tigoMoneyEnFavoritos() {
        compose.setContent { VinculoTheme(darkTheme = true) { PhoneRoute(phoneViewModel(), {}, {}) } }
        compose.onNodeWithTag("boton_codigos").performClick()
        compose.onNodeWithTag("panel_codigos").assertIsDisplayed()
        compose.onNodeWithText(context.getString(app.vinculo.feature.phone.R.string.cp_favorites)).assertIsDisplayed()
        compose.onNodeWithTag("codigo_tigo_money").assertIsDisplayed().performClick()
        compose.waitUntil(3_000) { compose.onAllNodes(hasTestTag("panel_codigos")).fetchSemanticsNodes().isEmpty() }
        compose.waitUntil(3_000) { compose.onAllNodes(hasText("*555#")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(compose.onAllNodes(hasTestTag("hoja_codigo")).fetchSemanticsNodes().isEmpty())
    }

    /** «Códigos» abajo a la izquierda, en la fila del botón de llamar y debajo del teclado. */
    @Test
    fun botonCodigosJuntoAlDeLlamar() {
        compose.setContent { VinculoTheme(darkTheme = true) { PhoneRoute(phoneViewModel(), {}, {}) } }
        comprobarPosicion()
    }

    /** Lo mismo en una pantalla pequeña (320×568 dp): sin solaparse y el panel cabe. */
    @Test
    fun botonCodigosEnPantallaPequena() {
        compose.setContent {
            VinculoTheme(darkTheme = true) {
                Box(Modifier.requiredSize(320.dp, 568.dp)) { PhoneRoute(phoneViewModel(), {}, {}) }
            }
        }
        comprobarPosicion()
        compose.onNodeWithTag("boton_codigos").performClick()
        compose.onNodeWithTag("panel_codigos").assertIsDisplayed().assertHeightIsAtLeast(150.dp)
    }

    private fun comprobarPosicion() {
        compose.waitForIdle()
        val codigos = compose.onNodeWithTag("boton_codigos").assertIsDisplayed().getUnclippedBoundsInRoot()
        val llamar = compose.onNodeWithTag("boton_llamar").assertIsDisplayed().getUnclippedBoundsInRoot()
        val cero = compose.onNode(hasText("0") and hasClickAction()).getUnclippedBoundsInRoot()
        val asterisco = compose.onNode(hasText("*") and hasClickAction()).getUnclippedBoundsInRoot()
        // A la izquierda del de llamar, sin tocarlo.
        assertTrue("Códigos no está a la izquierda", codigos.right <= llamar.left)
        // En la misma fila (centros verticales casi iguales).
        val centroC = (codigos.top + codigos.bottom) / 2
        val centroL = (llamar.top + llamar.bottom) / 2
        assertTrue("no están alineados: $centroC vs $centroL", abs(centroC.value - centroL.value) < 8f)
        // Debajo del teclado, sin solaparse, y bajo la columna izquierda (la del *).
        assertTrue("se solapa con el teclado", codigos.top >= cero.bottom)
        val centroX = (codigos.left + codigos.right) / 2
        assertTrue("no está bajo la columna izquierda", centroX > asterisco.left && centroX < asterisco.right)
        // El botón de llamar sigue centrado bajo el 0.
        val centroLlamarX = (llamar.left + llamar.right) / 2
        assertTrue("llamar no está centrado", centroLlamarX > cero.left && centroLlamarX < cero.right)
    }

    private fun simDePrueba(slot: Int, sub: Int) = SimLine(
        slot = slot, subscriptionId = sub, name = "Daniel" + if (slot == 1) " 2" else "", carrier = "TIGO", detectedNumber = "",
        color = 0, mcc = "708", mnc = "02", countryIso = "hn", operator = OperatorRegistry.byKey(OperatorRegistry.TIGO_HN),
    )

    /**
     * «Mis números» con dos SIM: «Cambiar» se ve en horizontal (también en 320 dp), edita la SIM
     * correcta, valida y guarda en E.164, y cada SIM conserva su número.
     */
    @Test
    fun misNumerosCambiarConDosSim() {
        val guardados = mutableListOf<Triple<Int, String, NumberOrigin>>()
        var ajustes by mutableStateOf(
            AppSettings(simNumbers = mapOf(0 to "+50493301482", 1 to "+50493301464"), simNumberOrigins = mapOf(0 to NumberOrigin.Manual, 1 to NumberOrigin.Manual)),
        )
        val lineas = listOf(simDePrueba(0, 11), simDePrueba(1, 12))
        compose.setContent {
            VinculoTheme(darkTheme = true) {
                Box(Modifier.requiredSize(320.dp, 1200.dp)) {
                    MyNumbersScreen(
                        lines = lineas, hasPermission = true, settings = ajustes, detectCodeFor = { "*594#" },
                        onRequestPermission = {}, onBack = {}, onDetect = {},
                        onSave = { slot, numero, origen ->
                            guardados += Triple(slot, numero, origen)
                            ajustes = ajustes.copy(simNumbers = ajustes.simNumbers + (slot to numero), simNumberOrigins = ajustes.simNumberOrigins + (slot to origen))
                        },
                    )
                }
            }
        }
        // «Cambiar» en horizontal: más ancho que alto y una sola línea de texto.
        listOf(0, 1).forEach { slot ->
            val b = compose.onNodeWithTag("cambiar_$slot").assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("botón Cambiar comprimido: ${b.right - b.left} × ${b.bottom - b.top}", (b.right - b.left) >= 56.dp && (b.bottom - b.top) <= 90.dp)
        }
        compose.onAllNodesWithText(context.getString(SettingsR.string.mn_edit), useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val alto = with(compose.density) { n.size.height.toDp() }
            assertTrue("el texto «Cambiar» ocupa varias líneas ($alto)", alto < 28.dp)
        }
        // Editar la SIM 2: muestra su número y guarda en E.164 solo para la ranura 1.
        compose.onNodeWithTag("cambiar_1").performClick()
        compose.onNodeWithTag("editor_numero_1").assertIsDisplayed()
        compose.onNodeWithTag("campo_numero").assertTextContains("+504 9330-1464")
        compose.onNodeWithTag("campo_numero").performTextReplacement("9999")
        compose.onNodeWithTag("guardar_numero").assertIsNotEnabled()
        compose.onNodeWithTag("campo_numero").performTextReplacement("9330 1499")
        compose.onNodeWithTag("guardar_numero").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals(listOf(Triple(1, "+50493301499", NumberOrigin.Manual)), guardados)
        compose.onNodeWithTag("numero_sim_1").assertTextEquals("+504 9330-1499")
        compose.onNodeWithTag("numero_sim_0").assertTextEquals("+504 9330-1482")
        // Editar la SIM 1 con un número internacional.
        compose.onNodeWithTag("cambiar_0").performClick()
        compose.onNodeWithTag("campo_numero").performTextReplacement("+34 612 34 56 78")
        compose.onNodeWithTag("guardar_numero").performClick()
        compose.waitForIdle()
        assertEquals(Triple(0, "+34612345678", NumberOrigin.Manual), guardados.last())
        compose.onNodeWithTag("numero_sim_1").assertTextEquals("+504 9330-1499")
    }

    /** El número de cada SIM se guarda en disco por separado, con su origen. */
    @Test
    fun numerosPorSimPersisten() = runBlocking {
        val repo = container.settingsRepository
        val antes = repo.settings.first()
        try {
            repo.setSimNumber(0, "+50493301482", NumberOrigin.Manual)
            repo.setSimNumber(1, "+50493301464", NumberOrigin.Operator)
            val leido = repo.settings.first()
            assertEquals("+50493301482", leido.simNumbers[0])
            assertEquals("+50493301464", leido.simNumbers[1])
            assertEquals(NumberOrigin.Manual, leido.simNumberOrigins[0])
            assertEquals(NumberOrigin.Operator, leido.simNumberOrigins[1])
            repo.setSimNumber(1, "")
            val borrado = repo.settings.first()
            assertEquals(null, borrado.simNumbers[1])
            assertEquals("+50493301482", borrado.simNumbers[0])
        } finally {
            (0..1).forEach { slot ->
                repo.setSimNumber(slot, antes.simNumbers[slot].orEmpty(), antes.simNumberOrigins[slot] ?: NumberOrigin.Manual)
            }
        }
    }

    /** Menú ⋮ de Mensajes: «Marcar todos como leídos» y «Ajustes». */
    @Test
    fun menuDeMensajes() {
        var marcar = 0
        var ajustes = 0
        compose.setContent {
            VinculoTheme(darkTheme = true) {
                ConversationsScreen(
                    state = ConversationsUiState(loading = false),
                    onQueryChange = {}, onFilterChange = {}, onOpenThread = {}, onNewMessage = {},
                    onTogglePinned = {}, onToggleArchived = {}, onMarkRead = {}, onBlock = {}, onDelete = {},
                    onOpenSettings = { ajustes++ },
                    onMarkAllRead = { marcar++ },
                )
            }
        }
        compose.onNodeWithTag("menu_mensajes").performClick()
        compose.onNodeWithTag("marcar_todos_leidos").performClick()
        compose.onNodeWithTag("menu_mensajes").performClick()
        compose.onNodeWithTag("ajustes_mensajes").performClick()
        assertEquals(1, marcar)
        assertEquals(1, ajustes)
    }

    /**
     * «Marcar todos como leídos» con el proveedor real. Sin el rol de SMS, Android no deja escribir:
     * el resultado debe decirlo y no tocar nada. Con el rol (si el dispositivo ya lo tiene) se
     * inserta un SMS sin leer y se comprueba que queda leído. El rol no se concede aquí: hacerlo
     * desde la consola reinicia el proceso de la app y corta la ejecución de las pruebas.
     */
    @Test
    fun marcarTodosComoLeidosReal() = runBlocking {
        if (!SmsRole.isHeld(context)) {
            val r = container.messaging.repository.markAllRead()
            Log.i("NexoraDiagnostico", "Marcar todos sin rol de SMS -> $r")
            assertEquals(MarkAllReadResult.NeedsDefaultSmsApp, r)
            return@runBlocking
        }
        val valores = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, "+50499887766")
            put(Telephony.Sms.BODY, "Prueba sin leer")
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
        }
        val uri = context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, valores)
        assumeTrue("el proveedor de SMS no aceptó el mensaje de prueba", uri != null)
        try {
            val r = container.messaging.repository.markAllRead()
            Log.i("NexoraDiagnostico", "Marcar todos con rol de SMS -> $r")
            assertTrue("resultado: $r", r is MarkAllReadResult.Done)
            context.contentResolver.query(uri!!, arrayOf(Telephony.Sms.READ), null, null, null)!!.use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
            assertEquals(MarkAllReadResult.NothingUnread, container.messaging.repository.markAllRead())
        } finally {
            context.contentResolver.delete(uri!!, null, null)
        }
    }
}
