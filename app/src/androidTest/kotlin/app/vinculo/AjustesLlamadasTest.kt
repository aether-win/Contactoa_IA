package app.vinculo

import android.Manifest
import android.content.ClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.IncomingCallStyle
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.data.ToneKind
import app.vinculo.core.data.Tones
import app.vinculo.core.designsystem.theme.VinculoTheme
import app.vinculo.core.messaging.otp.OtpCodes
import app.vinculo.feature.settings.CallSettingsRoute
import app.vinculo.feature.settings.MyNumbersRoute
import app.vinculo.feature.settings.SoundsViewModel
import app.vinculo.feature.settings.TonePickerRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.vinculo.feature.settings.R as SettingsR

/**
 * Ajustes de llamadas (visualización de llamadas entrantes), tonos, «Mis números» y copiar
 * códigos. Guarda y restaura los ajustes del dispositivo.
 */
@RunWith(AndroidJUnit4::class)
class AjustesLlamadasTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val permisos: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS, Manifest.permission.READ_CONTACTS,
    )

    private val context get() = compose.activity
    private lateinit var settings: SettingsRepository
    private lateinit var antes: AppSettings
    private fun texto(id: Int) = context.getString(id)

    @Before
    fun guardar() = runBlocking {
        settings = SettingsRepository(compose.activity)
        antes = settings.settings.first()
    }

    @After
    fun restaurar() = runBlocking {
        settings.setIncomingCallStyle(antes.incomingCallStyle)
        settings.setCallRingtone(antes.callRingtone)
        settings.setMessageTone(antes.messageTone)
    }

    private fun viewModel() = SoundsViewModel(settings, Tones(context))

    @Test
    fun elegirMiniVentanaSeGuardaYSeVeSeleccionada() {
        val vm = viewModel()
        compose.activity.runOnUiThread {
            compose.activity.setContent { VinculoTheme(darkTheme = true) { CallSettingsRoute(vm, onBack = {}, onOpenTone = {}, onOpenMyNumbers = {}) } }
        }
        compose.onNodeWithText(texto(SettingsR.string.cs_incoming_display)).assertIsDisplayed()
        compose.onNodeWithText(texto(SettingsR.string.cs_full)).assertIsDisplayed()
        compose.onNodeWithText(texto(SettingsR.string.cs_popup)).assertIsDisplayed()
        compose.onNodeWithText(texto(SettingsR.string.cs_mini)).performClick()
        compose.waitUntil(5_000) { runBlocking { settings.settings.first().incomingCallStyle } == IncomingCallStyle.Mini }
        compose.onNodeWithText(texto(SettingsR.string.cs_mini)).assertIsSelected()
        // Persistencia: una pantalla nueva (como tras reiniciar) lo muestra elegido.
        val otra = viewModel()
        compose.activity.runOnUiThread {
            compose.activity.setContent { VinculoTheme(darkTheme = true) { CallSettingsRoute(otra, onBack = {}, onOpenTone = {}, onOpenMyNumbers = {}) } }
        }
        compose.waitUntil(5_000) { runCatching { compose.onNodeWithText(texto(SettingsR.string.cs_mini)).assertIsSelected() }.isSuccess }
    }

    @Test
    fun tonosDelSistemaSeEscuchanYSeEligen() {
        val vm = viewModel()
        compose.activity.runOnUiThread {
            compose.activity.setContent { VinculoTheme(darkTheme = true) { TonePickerRoute(vm, ToneKind.Call, onBack = {}) } }
        }
        compose.onNodeWithText(texto(SettingsR.string.tn_add_file)).assertIsDisplayed()
        compose.onNodeWithText(texto(SettingsR.string.tn_default)).assertIsDisplayed()
        compose.waitUntil(10_000) { vm.systemTones.value[ToneKind.Call]?.isNotEmpty() == true }
        val primero = vm.systemTones.value.getValue(ToneKind.Call).first()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(primero.title))
        compose.onNodeWithText(primero.title).performClick()
        compose.waitUntil(5_000) { runBlocking { settings.settings.first().callRingtone } == primero.uri }
        // Botón de escuchar: pasa a «Detener» mientras suena.
        compose.onAllNodes(hasContentDescription(texto(SettingsR.string.tn_play))).onFirst().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(texto(SettingsR.string.tn_stop))).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun misNumerosMuestraLasSim() {
        val vm = viewModel()
        compose.activity.runOnUiThread {
            compose.activity.setContent { VinculoTheme(darkTheme = true) { MyNumbersRoute(vm, onBack = {}) } }
        }
        compose.onNodeWithText(texto(SettingsR.string.mn_title)).assertIsDisplayed()
        // El emulador tiene una SIM: se muestra como «SIM 1».
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(context.getString(SettingsR.string.mn_sim, 1))).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun copiarCodigoLoDejaEnElPortapapeles() {
        assertTrue(OtpCodes.copy(context, "483921"))
        var leido: String? = null
        compose.activity.runOnUiThread {
            leido = context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()
        }
        compose.waitForIdle()
        assertEquals("483921", leido)
    }
}
