package app.vinculo

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * Reproduce el primer arranque real: abre MainActivity, pide el permiso de contactos con el
 * botón de la app, lo acepta en el diálogo del sistema y recorre las cuatro pestañas.
 * Si la app se cierra en cualquier punto, la prueba falla con la traza del error.
 */
@RunWith(AndroidJUnit4::class)
class ArranqueTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun texto(id: Int) = context.getString(id)

    private fun visible(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun primerArranqueConPermisoYPestanas() {
        val concedido = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (!concedido) {
            compose.waitUntil(10_000) { visible(texto(R.string.permission_grant)) }
            compose.onNodeWithText(texto(R.string.permission_grant)).performClick()
            // Diálogo del sistema: botón «Permitir» (el identificador cambia según la versión).
            val device = UiDevice.getInstance(instrumentation)
            val permitir = device.wait(
                Until.findObject(By.res(Pattern.compile(".*:id/permission_allow.*button"))),
                10_000,
            )
            permitir?.click()
        }
        // Con permiso, se ve la navegación principal.
        compose.waitUntil(15_000) { visible(texto(R.string.nav_contacts)) }
        listOf(R.string.nav_phone, R.string.nav_messages, R.string.nav_settings, R.string.nav_contacts).forEach { tab ->
            // El título de cada pantalla repite el nombre de la pestaña: se pulsa el elemento pulsable.
            compose.onAllNodes(hasText(texto(tab)) and hasClickAction())[0].performClick()
            compose.waitForIdle()
            Thread.sleep(1_500) // deja tiempo a cargas asíncronas (contactos, registro, ajustes)
            compose.waitForIdle()
        }
    }
}
