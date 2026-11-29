package app.vinculo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.vinculo.core.designsystem.theme.VinculoTheme
import app.vinculo.core.model.ContactSummary
import app.vinculo.feature.contacts.ContactSection
import app.vinculo.feature.contacts.ContactsScreen
import app.vinculo.feature.contacts.ContactsUiState
import app.vinculo.feature.messaging.conversations.ConversationsScreen
import app.vinculo.feature.messaging.conversations.ConversationsUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.vinculo.feature.contacts.R as ContactsR
import app.vinculo.feature.messaging.R as MessagingR

/** Pruebas de interfaz de pantallas sin estado (no necesitan permisos ni datos reales). */
@RunWith(AndroidJUnit4::class)
class PantallasUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private fun contacto(id: Long, nombre: String) = ContactSummary(id, "k$id", nombre, null, false, "+504 1234-5678")

    private val conContactos = ContactsUiState(
        loading = false,
        sections = listOf(ContactSection('A', listOf(contacto(1, "Ana"), contacto(2, "Alba")))),
        totalCount = 2,
    )

    @Test
    fun contactosVacioMuestraMensaje() {
        compose.setContent {
            VinculoTheme(darkTheme = false) {
                ContactsScreen(ContactsUiState(loading = false), {}, {}, {}, {}, {})
            }
        }
        compose.onNodeWithText(res.getString(ContactsR.string.contacts_empty_title)).assertIsDisplayed()
    }

    @Test
    fun pulsacionLargaSeleccionaYTocarAlternaEnModoSeleccion() {
        val alternados = mutableListOf<Long>()
        var abiertos = 0
        compose.setContent {
            VinculoTheme(darkTheme = true, amoled = true) {
                ContactsScreen(
                    state = conContactos,
                    onQueryChange = {}, onTabChange = {}, onOpenContact = { abiertos++ },
                    onCreateContact = {}, onOpenAppearance = {},
                    selection = setOf(1L),
                    onToggleSelection = { alternados += it },
                )
            }
        }
        // Barra de selección visible con el recuento.
        compose.onNodeWithText(res.getString(ContactsR.string.contacts_selected, 1)).assertIsDisplayed()
        compose.onNodeWithContentDescription(res.getString(ContactsR.string.contacts_delete)).assertIsDisplayed()
        // En modo selección, tocar alterna en lugar de abrir la ficha.
        compose.onNodeWithText("Alba").performClick()
        compose.onNodeWithText("Ana").performTouchInput { longClick() }
        assertEquals(listOf(2L, 1L), alternados)
        assertEquals(0, abiertos)
    }

    @Test
    fun avisoDeNotificacionesSoloSiSePide() {
        var activar = 0
        var descartar = 0
        compose.setContent {
            VinculoTheme(darkTheme = false) {
                ConversationsScreen(
                    state = ConversationsUiState(loading = false),
                    onQueryChange = {}, onFilterChange = {}, onOpenThread = {}, onNewMessage = {},
                    onTogglePinned = {}, onToggleArchived = {}, onMarkRead = {}, onBlock = {}, onDelete = {},
                    showNotificationPrompt = true,
                    onEnableNotifications = { activar++ },
                    onDismissNotificationPrompt = { descartar++ },
                )
            }
        }
        compose.onNodeWithText(res.getString(MessagingR.string.m_notif_prompt_title)).assertIsDisplayed()
        compose.onNodeWithText(res.getString(MessagingR.string.m_notif_prompt_enable)).performClick()
        compose.onNodeWithText(res.getString(MessagingR.string.m_not_now)).performClick()
        assertEquals(1, activar)
        assertEquals(1, descartar)
    }
}
