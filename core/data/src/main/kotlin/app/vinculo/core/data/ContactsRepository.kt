package app.vinculo.core.data

import app.vinculo.core.model.AccountRef
import app.vinculo.core.model.ContactDetail
import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.ContactSummary
import app.vinculo.core.model.DuplicateFinder
import kotlinx.coroutines.flow.Flow

/** Única puerta de acceso a los contactos del dispositivo. */
interface ContactsRepository {
    /** Lista completa ordenada por nombre; se vuelve a emitir cuando otra app cambia contactos. */
    fun observeContacts(): Flow<List<ContactSummary>>

    /** Ficha completa; se vuelve a emitir si el contacto cambia. `null` si ya no existe. */
    fun observeContact(id: Long): Flow<ContactDetail?>

    /** Borrador editable de un contacto existente. */
    suspend fun loadDraft(id: Long): ContactDraft?

    /** Crea o actualiza. Devuelve el id del contacto. Requiere WRITE_CONTACTS. */
    suspend fun save(draft: ContactDraft): Result<Long>

    /** Cuentas donde se pueden guardar contactos (la primera es la sugerida). */
    suspend fun writableAccounts(): List<AccountRef>

    /** Requiere WRITE_CONTACTS. */
    suspend fun setFavorite(id: Long, favorite: Boolean)

    /** Requiere WRITE_CONTACTS. Borra el contacto en todas sus cuentas. */
    suspend fun deleteContact(id: Long, lookupKey: String)

    /** Todos los contactos (o solo [ids]) como borradores, para exportar a vCard. */
    suspend fun exportDrafts(ids: Collection<Long>? = null): List<ContactDraft>

    /** Inserta contactos importados en [account]. Devuelve cuántos se guardaron. */
    suspend fun import(drafts: List<ContactDraft>, account: AccountRef, onProgress: (Int) -> Unit = {}): Int

    suspend fun duplicateCandidates(): List<DuplicateFinder.Candidate>

    /** Une varios contactos en uno solo (excepción de agregación del sistema). */
    suspend fun merge(ids: List<Long>)

    /** Convierte una URI de contacto, lookup o raw contact en id de contacto. */
    suspend fun resolveContactId(uri: String): Long?

    /** URI de datos de un teléfono/correo (para devolverla a otra app en un PICK). */
    suspend fun dataUriFor(contactId: Long, mimeType: String): String?
}
