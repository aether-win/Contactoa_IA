package app.vinculo

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.vinculo.core.designsystem.theme.VinculoTheme
import app.vinculo.feature.incall.CallOverlayContent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.vinculo.core.calls.CallManager
import app.vinculo.core.calls.CallPhase
import app.vinculo.core.calls.CallUi
import app.vinculo.core.calls.DialerRole
import app.vinculo.core.data.IncomingCallStyle
import app.vinculo.core.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.vinculo.feature.incall.R as InCallR

/**
 * Llamadas ENTRANTES reales en el emulador con los tres estilos de presentación.
 *
 * La llamada la genera el ordenador que ejecuta el emulador (consola «adb emu gsm call»):
 * la prueba escribe «NEXORA_LLAMAR» en el registro y el flujo de CI, que lo vigila, la
 * lanza. Fuera de CI no llega ninguna llamada y la prueba se omite (assume).
 */
abstract class LlamadaEntranteBase {
    @get:Rule
    val permisos: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_CONTACTS, Manifest.permission.ANSWER_PHONE_CALLS,
    )

    protected val instrumentation = InstrumentationRegistry.getInstrumentation()
    protected val context = instrumentation.targetContext
    protected val device = UiDevice.getInstance(instrumentation)
    protected val settings = SettingsRepository(context)
    private var estiloAntes = IncomingCallStyle.FullScreen
    private var proximidadAntes = true
    protected fun texto(id: Int) = context.getString(id)
    protected fun shell(cmd: String) = instrumentation.uiAutomation.executeShellCommand(cmd).close()

    @Before
    fun preparar() = runBlocking {
        estiloAntes = settings.settings.first().incomingCallStyle
        proximidadAntes = settings.settings.first().proximitySensor
        // El sensor de proximidad del emulador puede marcar «cerca» y apagar la pantalla al contestar.
        settings.setProximitySensor(false)
        shell("cmd role add-role-holder android.app.role.DIALER ${context.packageName}")
        shell("appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow")
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        val hasta = System.currentTimeMillis() + 8_000
        while (!DialerRole.isHeld(context) && System.currentTimeMillis() < hasta) Thread.sleep(250)
        assumeTrue("no se pudo hacer a Nexora app de teléfono", DialerRole.isHeld(context))
        terminarLlamadas()
    }

    @After
    fun limpiar() = runBlocking {
        terminarLlamadas()
        settings.setIncomingCallStyle(estiloAntes)
        settings.setProximitySensor(proximidadAntes)
    }

    protected fun terminarLlamadas() {
        Log.i("NexoraPrueba", "NEXORA_CANCELAR")
        CallManager.hangUpAll()
        val fin = System.currentTimeMillis() + 10_000
        while (CallManager.calls.value.isNotEmpty() && System.currentTimeMillis() < fin) Thread.sleep(250)
        // La ventana flotante de la llamada anterior se cierra sola (1,2 s después).
        val sinVentana = System.currentTimeMillis() + 5_000
        while (CallUi.overlayVisible.value && System.currentTimeMillis() < sinVentana) Thread.sleep(200)
        device.pressHome()
        Thread.sleep(800)
    }

    /** Pide la llamada al flujo de CI y espera a que suene en Nexora. */
    protected fun recibirLlamada() {
        Log.i("NexoraPrueba", "NEXORA_LLAMAR")
        val hasta = System.currentTimeMillis() + 30_000
        while (CallManager.calls.value.none { it.phase == CallPhase.Incoming } && System.currentTimeMillis() < hasta) Thread.sleep(200)
        assumeTrue("no llegó ninguna llamada (solo funciona en el emulador de CI)", CallManager.calls.value.any { it.phase == CallPhase.Incoming })
    }

    /** Ventanas visibles para accesibilidad (diagnóstico si falla). */
    protected fun ventanas(): String = runCatching {
        instrumentation.uiAutomation.windows.joinToString { w -> "${w.type}:${w.root?.packageName}:${w.title}" }
    }.getOrDefault("?")

    /** Otra app en primer plano, como cuando el usuario está usando el teléfono. */
    protected fun abrirOtraApp() {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        device.waitForIdle()
        Thread.sleep(1_500)
    }

    protected fun usarEstilo(estilo: IncomingCallStyle) = runBlocking {
        settings.setIncomingCallStyle(estilo)
        assertEquals(estilo, settings.settings.first().incomingCallStyle)
    }

    /**
     * La ventana flotante es real (se comprueba con su estado: abierta, sin pantalla completa
     * y con Ajustes de Android delante). UiAutomator no lista en el emulador las ventanas que
     * una app dibuja sobre otras, así que sus botones se pulsan en el mismo componente que
     * dibuja la ventana, con la llamada real.
     */
    protected fun comprobarVentanaFlotante() {
        val hasta = System.currentTimeMillis() + 6_000
        while (!CallUi.overlayVisible.value && System.currentTimeMillis() < hasta) Thread.sleep(100)
        assertTrue("la ventana flotante no se abrió [${CallUi.traceText()}]", CallUi.overlayVisible.value)
        Thread.sleep(1_000)
        assertEquals("se abrió la pantalla completa [${CallUi.traceText()}]", false, CallUi.fullScreenVisible.value)
        assertNull("se abrió la pantalla completa", device.findObject(By.text(texto(InCallR.string.i_reply))))
        assertTrue("la app de debajo ya no está visible", device.hasObject(By.pkg("com.android.settings")))
        val medida = System.currentTimeMillis() + 5_000
        while (!CallUi.traceText().contains("mostrada=") && System.currentTimeMillis() < medida) Thread.sleep(200)
        assertTrue("la ventana no tiene tamaño [${CallUi.traceText()}]", CallUi.traceText().contains("mostrada=true"))
    }

    protected fun esperarFase(fase: CallPhase?, mensaje: String) {
        val hasta = System.currentTimeMillis() + 10_000
        val listo = { if (fase == null) CallManager.calls.value.isEmpty() else CallManager.calls.value.any { it.phase == fase } }
        while (!listo() && System.currentTimeMillis() < hasta) Thread.sleep(200)
        assertTrue(mensaje, listo())
    }

}

/** Pantalla completa con una llamada entrante real (sin regla de Compose: solo UiAutomator). */
@RunWith(AndroidJUnit4::class)
class LlamadaEntranteTest : LlamadaEntranteBase() {
    @Test
    fun pantallaCompletaContestarYColgar() {
        usarEstilo(IncomingCallStyle.FullScreen)
        abrirOtraApp()
        recibirLlamada()
        // La pantalla completa de Nexora: «Responder con mensaje» solo existe ahí.
        assertNotNull("no se abrió la pantalla completa", device.wait(Until.findObject(By.text(texto(InCallR.string.i_reply))), 10_000))
        val contestar = device.wait(Until.findObject(By.desc(texto(InCallR.string.i_answer))), 5_000)
        assertNotNull("no aparece el botón Contestar", contestar)
        contestar!!.click()
        val activa = System.currentTimeMillis() + 10_000
        while (CallManager.calls.value.none { it.phase == CallPhase.Active } && System.currentTimeMillis() < activa) Thread.sleep(200)
        assertTrue("la llamada no se contestó", CallManager.calls.value.any { it.phase == CallPhase.Active })
        device.wakeUp()
        val colgar = device.wait(Until.findObject(By.desc(texto(InCallR.string.i_hang_up))), 8_000)
        assertNotNull(
            "no aparece el botón Colgar (pantalla encendida=${device.isScreenOn}) [${CallUi.traceText()}] " +
                "en pantalla: " + device.findObjects(By.pkg(context.packageName)).mapNotNull { it.text ?: it.contentDescription }.take(30),
            colgar,
        )
        colgar!!.click()
        val fin = System.currentTimeMillis() + 10_000
        while (CallManager.calls.value.isNotEmpty() && System.currentTimeMillis() < fin) Thread.sleep(200)
        assertTrue("la llamada no terminó", CallManager.calls.value.isEmpty())
    }

}

/** Ventana emergente pequeña y mini ventana con llamadas entrantes reales. */
@RunWith(AndroidJUnit4::class)
class VentanaFlotanteTest : LlamadaEntranteBase() {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun miniVentanaNoTapaLaAppYPermiteContestarYColgar() {
        assumeTrue(CallUi.canDrawOverlays(context))
        usarEstilo(IncomingCallStyle.Mini)
        abrirOtraApp()
        recibirLlamada()
        comprobarVentanaFlotante()
        // Cápsula: «Llamada entrante» con Rechazar y Contestar.
        var abierta by mutableStateOf(false)
        compose.setContent {
            VinculoTheme(darkTheme = true) {
                CallOverlayContent(IncomingCallStyle.Mini, abierta, { abierta = it }, emptyList(), onOpenFullScreen = {})
            }
        }
        compose.onNodeWithText(texto(InCallR.string.i_incoming)).assertExists()
        compose.onNodeWithContentDescription(texto(InCallR.string.i_decline)).assertExists()
        compose.onNodeWithContentDescription(texto(InCallR.string.i_answer)).performClick()
        esperarFase(CallPhase.Active, "no se contestó desde la cápsula")
        // Sigue en la cápsula (con botón de colgar) y la ventana real sigue abierta.
        assertTrue(CallUi.overlayVisible.value)
        assertEquals(false, CallUi.fullScreenVisible.value)
        compose.onNodeWithContentDescription(texto(InCallR.string.i_hang_up)).performClick()
        esperarFase(null, "no se colgó desde la cápsula")
        // La ventana real se cierra sola.
        val hasta = System.currentTimeMillis() + 6_000
        while (CallUi.overlayVisible.value && System.currentTimeMillis() < hasta) Thread.sleep(200)
        assertEquals(false, CallUi.overlayVisible.value)
    }

    @Test
    fun ventanaEmergenteRechazar() {
        assumeTrue(CallUi.canDrawOverlays(context))
        usarEstilo(IncomingCallStyle.Popup)
        abrirOtraApp()
        recibirLlamada()
        comprobarVentanaFlotante()
        // Tarjeta abierta: Contestar y Rechazar con texto, Responder con mensaje, pantalla completa.
        var abierta by mutableStateOf(true)
        compose.setContent {
            VinculoTheme(darkTheme = true) {
                CallOverlayContent(IncomingCallStyle.Popup, abierta, { abierta = it }, emptyList(), onOpenFullScreen = {})
            }
        }
        compose.onNodeWithText(texto(InCallR.string.i_answer)).assertExists()
        compose.onNodeWithContentDescription(texto(InCallR.string.i_open_full)).assertExists()
        compose.onNodeWithContentDescription(texto(InCallR.string.i_reply)).assertExists()
        compose.onNodeWithText(texto(InCallR.string.i_decline)).performClick()
        esperarFase(null, "no se rechazó desde la tarjeta")
        val hasta = System.currentTimeMillis() + 6_000
        while (CallUi.overlayVisible.value && System.currentTimeMillis() < hasta) Thread.sleep(200)
        assertEquals("la ventana no se cerró sola", false, CallUi.overlayVisible.value)
    }
}
