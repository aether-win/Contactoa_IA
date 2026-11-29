package app.vinculo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.vinculo.core.data.Palette
import app.vinculo.core.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Ajustes guardados con DataStore en el dispositivo (restaura los valores al terminar). */
@RunWith(AndroidJUnit4::class)
class AjustesInstrumentadoTest {
    private val settings = SettingsRepository(InstrumentationRegistry.getInstrumentation().targetContext)

    @Test
    fun miNumeroYPaletaSePersisten() = runBlocking {
        val antes = settings.settings.first()
        try {
            settings.setMyNumber("  +504 9999-0000  ")
            assertEquals("+504 9999-0000", settings.settings.first().myNumber)
            settings.setPalette(Palette.Indigo)
            assertEquals(Palette.Indigo, settings.settings.first().palette)
            settings.setNotificationPromptDismissed(true)
            assertEquals(true, settings.settings.first().notificationPromptDismissed)
        } finally {
            settings.setMyNumber(antes.myNumber)
            settings.setPalette(antes.palette)
            settings.setNotificationPromptDismissed(antes.notificationPromptDismissed)
        }
    }
}
