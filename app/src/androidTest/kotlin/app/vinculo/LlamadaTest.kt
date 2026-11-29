package app.vinculo

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.vinculo.core.calls.AudioInfo
import app.vinculo.core.calls.CallInfo
import app.vinculo.core.calls.CallManager
import app.vinculo.core.calls.CallPhase
import app.vinculo.core.calls.DialerRole
import app.vinculo.core.designsystem.theme.VinculoTheme
import app.vinculo.feature.incall.InCallOptions
import app.vinculo.feature.incall.InCallScreen
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.vinculo.feature.incall.R as InCallR

/** Pantalla de llamada: estados (interfaz) y una llamada real en el emulador. */
@RunWith(AndroidJUnit4::class)
class LlamadaTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val permisos: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CONTACTS)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private fun texto(id: Int) = context.getString(id)

    private fun llamada(phase: CallPhase, connectedAt: Long = 0) = CallInfo(
        id = "prueba", number = "+50499887766", phase = phase, connectedAt = connectedAt,
        isConference = false, canHold = true, canMerge = false, canSwap = false, simChoices = emptyList(), endReason = null,
    )

    @Test
    fun entranteMuestraContestarYRechazar() {
        compose.setContent { VinculoTheme(darkTheme = true) { InCallScreen(listOf(llamada(CallPhase.Incoming)), AudioInfo(), InCallOptions(), onAddCall = {}, onMinimize = null) } }
        compose.onNodeWithText(texto(InCallR.string.i_incoming)).assertIsDisplayed()
        compose.onNodeWithText(texto(InCallR.string.i_answer)).assertIsDisplayed()
        compose.onNodeWithText(texto(InCallR.string.i_decline)).assertIsDisplayed()
        compose.onNodeWithText(texto(InCallR.string.i_reply)).assertIsDisplayed()
    }

    @Test
    fun enCursoMuestraControlesYCronometro() {
        compose.setContent {
            VinculoTheme(darkTheme = true) {
                InCallScreen(listOf(llamada(CallPhase.Active, System.currentTimeMillis() - 65_000)), AudioInfo(), InCallOptions(), onAddCall = {}, onMinimize = null)
            }
        }
        listOf(InCallR.string.i_mute, InCallR.string.i_keypad, InCallR.string.i_speaker, InCallR.string.i_hold, InCallR.string.i_hang_up)
            .forEach { compose.onNodeWithText(texto(it)).assertIsDisplayed() }
        compose.waitUntil(3_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("01:0", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Tamaño de un Samsung Galaxy (≈412×891 dp): el cronómetro debe verse, no quedar sin sitio. */
    @Test
    fun cronometroVisibleEnPantallaDeSamsung() {
        compose.setContent {
            VinculoTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.requiredSize(412.dp, 860.dp)) {
                    InCallScreen(listOf(llamada(CallPhase.Active, System.currentTimeMillis() - 65_000)), AudioInfo(), InCallOptions(), onAddCall = {}, onMinimize = {})
                }
            }
        }
        compose.waitUntil(3_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("01:0", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        // El fallo en el Samsung: el cronómetro existía pero con altura 0 (sin sitio). El cuadro de
        // prueba es más alto que la pantalla del emulador, así que se mide la altura, no si cabe.
        compose.onNode(androidx.compose.ui.test.hasText("01:0", substring = true)).assertHeightIsAtLeast(16.dp)
        compose.onNodeWithText(texto(InCallR.string.i_hang_up)).assertHeightIsAtLeast(10.dp)
    }

    @Test
    fun sinLlamadasMuestraFinalizada() {
        compose.setContent { VinculoTheme(darkTheme = true) { InCallScreen(emptyList(), AudioInfo(), InCallOptions(), onAddCall = {}, onMinimize = null) } }
        compose.onNodeWithText(texto(InCallR.string.i_ended)).assertIsDisplayed()
    }

    /**
     * Llamada real: Nexora como app de teléfono (comando del sistema, solo en pruebas), llamada
     * al número de prueba del emulador, comprobar que aparece la pantalla de Nexora y colgar.
     * Se omite donde no se puede asignar el rol (por ejemplo, un teléfono sin permisos de shell).
     */
    @Test
    fun llamadaRealConPantallaDeNexora() {
        val pkg = context.packageName
        instrumentation.uiAutomation.executeShellCommand("cmd role add-role-holder android.app.role.DIALER $pkg").close()
        val deadline = System.currentTimeMillis() + 8_000
        while (!DialerRole.isHeld(context) && System.currentTimeMillis() < deadline) Thread.sleep(250)
        assumeTrue("no se pudo hacer a Nexora app de teléfono en este dispositivo", DialerRole.isHeld(context))

        assertTrue("Telecom no aceptó la llamada", DialerRole.placeCall(context, "5551234"))
        val device = UiDevice.getInstance(instrumentation)
        val colgar = device.wait(Until.findObject(By.desc(texto(InCallR.string.i_hang_up))), 20_000)
        assertNotNull("no apareció la pantalla de llamada de Nexora", colgar)
        assertTrue("CallManager no recibió la llamada", CallManager.calls.value.isNotEmpty())
        colgar!!.click()
        val fin = System.currentTimeMillis() + 15_000
        while (CallManager.calls.value.isNotEmpty() && System.currentTimeMillis() < fin) Thread.sleep(250)
        assertTrue("la llamada no terminó al colgar", CallManager.calls.value.isEmpty())
    }
}
