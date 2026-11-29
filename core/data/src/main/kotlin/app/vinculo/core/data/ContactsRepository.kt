package app.vinculo.core.data

import app.vinculo.core.model.ContactDetail
import app.vinculo.core.model.ContactSummary
import kotlinx.coroutines.flow.Flow

/** Única puerta de acceso a los contactos del dispositivo. */
interface ContactsRepository {
    /** Lista completa ordenada por nombre; se vuelve a emitir cuando otra app cambia contactos. */
    fun observeContacts(): Flow<List<ContactSummary>>

    /** Ficha completa; se vuelve a emitir si el contacto cambia. `null` si ya no existe. */
    fun observeContact(id: Long): Flow<ContactDetail?>

    /** Requiere WRITE_CONTACTS. */
    suspend fun setFavorite(id: Long, favorite: Boolean)

    /** Requiere WRITE_CONTACTS. Borra el contacto en todas sus cuentas. */
    suspend fun deleteContact(id: Long, lookupKey: String)
}
