package app.vinculo

import android.Manifest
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
        // Toque abajo del todo (sobre el teclado), fuera del panel.
        compose.onNodeWithTag("fuera_panel").performTouchInput { click(Offset(centerX, bottom - 6f)) }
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
     * Motor real en el emulador: se envía un USSD por la API oficial y se registra lo que Android
     * contestó, sin suponer nada. Solo se exige coherencia: una «respuesta» siempre trae texto.
     */
    @Test
    fun motorUssdRegistraElResultadoReal() = runBlocking {
        val resultado = CodeRunner.run(context, "*123#", null)
        Log.i("NexoraDiagnostico", "USSD *123# en emulador -> $resultado")
        if (resultado is CodeOutcome.Response) assertTrue(resultado.text.isNotBlank())
        val mmi = CodeRunner.run(context, "*#21#", null)
        Log.i("NexoraDiagnostico", "MMI *#21# en emulador -> $mmi")
        // *#06# (IMEI) siempre se deriva: Android no deja leerlo a otras apps.
        val imei = CodeRunner.run(context, "*#06#", null)
        Log.i("NexoraDiagnostico", "IMEI *#06# en emulador -> $imei")
        assertFalse(imei is CodeOutcome.Response)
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
