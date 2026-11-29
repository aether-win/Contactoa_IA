package app.vinculo

import android.Manifest
import android.provider.ContactsContract
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import app.vinculo.core.data.AndroidContactsRepository
import app.vinculo.core.data.PhoneLookup
import app.vinculo.core.designsystem.theme.VinculoTheme
import app.vinculo.core.model.AccountRef
import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.DraftField
import app.vinculo.core.model.FieldLabel
import app.vinculo.feature.editor.EditorRoute
import app.vinculo.feature.editor.EditorViewModel
import app.vinculo.feature.editor.Prefill
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.vinculo.feature.editor.R as EditorR

/**
 * Nuevo contacto con número internacional: Honduras por defecto, formato mientras se
 * escribe, búsqueda de país, pegado con prefijo, guardado en E.164 y aviso de duplicado.
 * Usa la agenda real del emulador y borra lo que crea.
 */
@RunWith(AndroidJUnit4::class)
class NuevoContactoTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val permisos: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = AndroidContactsRepository(context.contentResolver)
    private val creados = mutableListOf<Long>()
    private fun texto(id: Int) = context.getString(id)

    private fun abrirEditor(onSaved: (Long) -> Unit = { creados += it }) {
        val vm = EditorViewModel(repository, context.contentResolver, null, Prefill()) { number ->
            PhoneLookup.get(context).find(number)?.let { it.contactId to it.name }
        }
        compose.setContent { VinculoTheme(darkTheme = true) { EditorRoute(vm, onClose = {}, onSaved = onSaved) } }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("+504")).fetchSemanticsNodes().isNotEmpty() }
    }

    @After
    fun borrar() = runBlocking {
        creados.forEach { id ->
            runCatching { context.contentResolver.delete(android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), null, null) }
        }
    }

    @Test
    fun hondurasPorDefectoFormatoYGuardadoE164() {
        val nombre = "NEXORA E164 ${System.currentTimeMillis()}"
        abrirEditor()
        compose.onNodeWithText("+504").assertIsDisplayed()
        compose.onNodeWithTag("campo_telefono").performTextInput("99643422")
        compose.onNodeWithTag("campo_telefono").assertTextContains("9964-3422")
        compose.onNodeWithText(texto(EditorR.string.e_kind_mobile) + " · Honduras").assertIsDisplayed()
        compose.onNode(hasText(texto(EditorR.string.e_given)) and hasSetTextAction()).performTextInput(nombre)
        compose.onNodeWithTag("guardar_contacto").performClick()
        compose.waitUntil(10_000) { creados.isNotEmpty() }
        // En la agenda queda en E.164.
        val numero = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?", arrayOf(creados.first().toString()), null,
        )!!.use { c -> c.moveToFirst(); c.getString(0) }
        assertEquals("+50499643422", numero)
    }

    @Test
    fun buscarPaisYConservarElNumero() {
        abrirEditor()
        compose.onNodeWithTag("campo_telefono").performTextInput("5512345678")
        compose.onNodeWithTag("selector_pais").performClick()
        compose.onNodeWithTag("buscar_pais").performTextInput("méx")
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("México")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("México").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("+52")).fetchSemanticsNodes().isNotEmpty() }
        // El número se conserva y se formatea como mexicano.
        compose.onNodeWithTag("campo_telefono").assertTextContains("55 1234 5678")
    }

    @Test
    fun pegarConPrefijoCambiaElPais() {
        abrirEditor()
        compose.onNodeWithTag("campo_telefono").performTextReplacement("+34 612 34 56 78")
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("+34")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("campo_telefono").assertTextContains("612 34 56 78")
    }

    @Test
    fun avisaSiElNumeroYaExiste() = runBlocking {
        val existente = repository.save(
            ContactDraft(account = AccountRef.Local, given = "NEXORA Existente ${System.currentTimeMillis()}", phones = listOf(DraftField("+50499112233", FieldLabel.Mobile))),
        ).getOrThrow()
        creados += existente
        var guardado = false
        abrirEditor(onSaved = { if (it != existente) creados += it; guardado = true })
        compose.onNodeWithTag("campo_telefono").performTextInput("99112233")
        compose.onNode(hasText(texto(EditorR.string.e_given)) and hasSetTextAction()).performTextInput("NEXORA Repetido")
        compose.onNodeWithTag("guardar_contacto").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText(texto(EditorR.string.e_dup_title))).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("no debía guardarse sin confirmar", !guardado)
    }
}
