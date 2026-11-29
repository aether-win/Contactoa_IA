package app.vinculo

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import app.vinculo.core.data.AndroidContactsRepository
import app.vinculo.core.model.AccountRef
import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.DraftField
import app.vinculo.core.model.FieldLabel
import app.vinculo.core.vcard.VCardParser
import app.vinculo.core.vcard.VCardWriter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Contactos reales en el proveedor del sistema (emulador o dispositivo de pruebas).
 * Crea un contacto local con un nombre único, lo verifica y lo borra al terminar.
 * No toca otros contactos del dispositivo.
 */
@RunWith(AndroidJUnit4::class)
class ContactosInstrumentadoTest {

    @get:Rule
    val permisos: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = AndroidContactsRepository(context.contentResolver)

    private fun borrador(nombre: String) = ContactDraft(
        account = AccountRef.Local,
        given = nombre,
        family = "Prueba",
        phones = listOf(DraftField("+504 9988-7766", FieldLabel.Mobile)),
        emails = listOf(DraftField("prueba@ejemplo.hn", FieldLabel.Work)),
        note = "Creado por ContactosInstrumentadoTest",
    )

    @Test
    fun crearLeerFavoritoExportarYEliminar() = runBlocking {
        val nombre = "NEXORA ${System.currentTimeMillis()}"
        val id = repository.save(borrador(nombre)).getOrThrow()
        try {
            // La lista observada (ContentObserver) debe incluir el contacto nuevo.
            val resumen = withTimeout(10_000) {
                repository.observeContacts().first { lista -> lista.any { it.id == id } }
            }.first { it.id == id }
            assertTrue(resumen.displayName.contains(nombre))
            assertEquals("+504 9988-7766", resumen.primaryPhone)

            // Lectura completa para el editor.
            val draft = repository.loadDraft(id)!!
            assertEquals(nombre, draft.given)
            assertEquals(listOf("prueba@ejemplo.hn"), draft.emails.map { it.value })

            // Favorito.
            repository.setFavorite(id, true)
            withTimeout(10_000) { repository.observeContacts().first { l -> l.any { it.id == id && it.isFavorite } } }

            // Exportar a vCard y volver a leerlo.
            val vcard = VCardWriter.write(repository.exportDrafts(listOf(id)))
            val leido = VCardParser.parse(vcard).single()
            assertEquals(nombre, leido.given)
            assertEquals("+504 9988-7766", leido.phones.single().value)
        } finally {
            repository.deleteContact(id, repository.observeContacts().first().firstOrNull { it.id == id }?.lookupKey ?: "")
        }
        val sigue = repository.observeContacts().first().any { it.id == id }
        assertTrue("el contacto de prueba debía eliminarse", !sigue)
    }

    @Test
    fun duplicadosSoloSeSugieren() = runBlocking {
        // Con el mismo nombre, el propio Android une los registros al guardarlos (agregación
        // del proveedor), así que no llegan a ser duplicados. El caso real que la app debe
        // sugerir es otro nombre con el mismo teléfono, como «Mamá» y «Madre».
        val sufijo = System.currentTimeMillis()
        val a = repository.save(borrador("Mamá $sufijo")).getOrThrow()
        val b = repository.save(borrador("Madre $sufijo")).getOrThrow()
        try {
            assertTrue("el proveedor no debía unirlos por sí solo", a != b)
            val candidatos = repository.duplicateCandidates()
            val grupos = app.vinculo.core.model.DuplicateFinder.find(candidatos)
            assertTrue(grupos.any { g -> g.map { it.id }.containsAll(listOf(a, b)) })
            // Buscar duplicados no debe unir ni borrar nada por sí solo.
            val ids = repository.observeContacts().first().map { it.id }
            assertTrue(a in ids && b in ids)
        } finally {
            val lista = repository.observeContacts().first()
            listOf(a, b).forEach { id -> lista.firstOrNull { it.id == id }?.let { repository.deleteContact(it.id, it.lookupKey) } }
        }
    }
}
