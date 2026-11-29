package app.vinculo.core.data

import android.content.ContentResolver
import android.content.ContentValues
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization as OrgKind
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import app.vinculo.core.model.ContactDetail
import app.vinculo.core.model.ContactSummary
import app.vinculo.core.model.FieldLabel
import app.vinculo.core.model.LabeledValue
import app.vinculo.core.model.Organization
import app.vinculo.core.model.PersonName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext

/** Implementación sobre el proveedor de contactos del sistema (ContactsContract). */
class AndroidContactsRepository(
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ContactsRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeContacts(): Flow<List<ContactSummary>> =
        changes(Contacts.CONTENT_URI)
            .mapLatest { safeQuery(emptyList()) { loadSummaries() } }
            .flowOn(io)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeContact(id: Long): Flow<ContactDetail?> =
        changes(Contacts.CONTENT_URI)
            .mapLatest { safeQuery(null) { loadDetail(id) } }
            .flowOn(io)

    override suspend fun setFavorite(id: Long, favorite: Boolean) = withContext(io) {
        val values = ContentValues().apply { put(Contacts.STARRED, if (favorite) 1 else 0) }
        resolver.update(Contacts.CONTENT_URI, values, "${Contacts._ID} = ?", arrayOf(id.toString()))
        Unit
    }

    override suspend fun deleteContact(id: Long, lookupKey: String) = withContext(io) {
        resolver.delete(Contacts.getLookupUri(id, lookupKey), null, null)
        Unit
    }

    // ---------------------------------------------------------------- lectura

    private fun loadSummaries(): List<ContactSummary> {
        val phones = loadPrimaryPhones()
        val projection = arrayOf(
            Contacts._ID,
            Contacts.LOOKUP_KEY,
            Contacts.DISPLAY_NAME_PRIMARY,
            Contacts.PHOTO_THUMBNAIL_URI,
            Contacts.STARRED,
        )
        val result = ArrayList<ContactSummary>()
        resolver.query(
            Contacts.CONTENT_URI, projection, null, null,
            "${Contacts.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(2)?.takeIf(String::isNotBlank) ?: continue
                result += ContactSummary(
                    id = id,
                    lookupKey = c.getString(1).orEmpty(),
                    displayName = name,
                    photoThumbUri = c.getString(3),
                    isFavorite = c.getInt(4) == 1,
                    primaryPhone = phones[id],
                )
            }
        }
        return result
    }

    /** Un número por contacto: el marcado como predeterminado o, si no hay, el primero. */
    private fun loadPrimaryPhones(): Map<Long, String> {
        val map = HashMap<Long, String>()
        val projection = arrayOf(Phone.CONTACT_ID, Phone.NUMBER, Phone.IS_SUPER_PRIMARY)
        resolver.query(Phone.CONTENT_URI, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val number = c.getString(1) ?: continue
                if (c.getInt(2) == 1 || id !in map) map[id] = number
            }
        }
        return map
    }

    private fun loadDetail(id: Long): ContactDetail? {
        val head = resolver.query(
            Contacts.CONTENT_URI,
            arrayOf(Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_URI, Contacts.STARRED),
            "${Contacts._ID} = ?", arrayOf(id.toString()), null,
        )?.use { c ->
            if (!c.moveToFirst()) null
            else Header(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getString(2), c.getInt(3) == 1)
        } ?: return null

        val rows = DetailRows()
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4, Data.DATA5, Data.DATA6),
            "${Data.CONTACT_ID} = ?", arrayOf(id.toString()),
            "${Data.IS_SUPER_PRIMARY} DESC, ${Data._ID} ASC",
        )?.use { c -> while (c.moveToNext()) rows.add(c) }

        return ContactDetail(
            id = id,
            lookupKey = head.lookupKey,
            name = (rows.name ?: PersonName(display = head.displayName))
                .copy(display = head.displayName, nickname = rows.nickname),
            photoUri = head.photoUri,
            isFavorite = head.starred,
            organization = rows.organization?.takeUnless { it.isEmpty },
            phones = rows.phones.distinctBy { it.value.filter(Char::isDigit) },
            emails = rows.emails.distinctBy { it.value.lowercase() },
            addresses = rows.addresses.distinctBy { it.value },
            websites = rows.websites.distinctBy { it.value },
            events = rows.events.distinctBy { it.value to it.label },
            note = rows.note,
        )
    }

    private data class Header(val lookupKey: String, val displayName: String, val photoUri: String?, val starred: Boolean)

    /** Acumula las filas de la tabla Data agrupándolas por tipo (MIMETYPE). */
    private class DetailRows {
        var name: PersonName? = null
        var nickname: String? = null
        var organization: Organization? = null
        var note: String? = null
        val phones = mutableListOf<LabeledValue>()
        val emails = mutableListOf<LabeledValue>()
        val addresses = mutableListOf<LabeledValue>()
        val websites = mutableListOf<LabeledValue>()
        val events = mutableListOf<LabeledValue>()

        fun add(c: Cursor) {
            val data1 = c.getString(1)?.trim().orEmpty()
            val type = if (c.isNull(2)) -1 else c.getInt(2)
            val label = c.getString(3)
            when (c.getString(0)) {
                StructuredName.CONTENT_ITEM_TYPE -> if (name == null) name = PersonName(
                    display = data1,
                    given = c.getString(2),
                    family = c.getString(3),
                    prefix = c.getString(4),
                    middle = c.getString(5),
                    suffix = c.getString(6),
                )
                Phone.CONTENT_ITEM_TYPE -> if (data1.isNotEmpty()) phones += LabeledValue(data1, phoneLabel(type, label))
                Email.CONTENT_ITEM_TYPE -> if (data1.isNotEmpty()) emails += LabeledValue(data1, emailLabel(type, label))
                StructuredPostal.CONTENT_ITEM_TYPE -> if (data1.isNotEmpty()) addresses += LabeledValue(data1, postalLabel(type, label))
                Website.CONTENT_ITEM_TYPE -> if (data1.isNotEmpty()) websites += LabeledValue(data1, websiteLabel(type, label))
                Event.CONTENT_ITEM_TYPE -> if (data1.isNotEmpty()) events += LabeledValue(data1, eventLabel(type, label))
                Nickname.CONTENT_ITEM_TYPE -> if (nickname == null && data1.isNotEmpty()) nickname = data1
                Note.CONTENT_ITEM_TYPE -> if (note == null && data1.isNotEmpty()) note = data1
                OrgKind.CONTENT_ITEM_TYPE -> if (organization == null) organization =
                    Organization(company = data1.ifEmpty { null }, title = c.getString(4)?.trim()?.ifEmpty { null })
            }
        }
    }

    // ---------------------------------------------------------------- utilidades

    /** Emite una vez al empezar y otra cada vez que cambia el contenido observado. */
    private fun changes(uri: Uri): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        trySend(Unit)
        try {
            resolver.registerContentObserver(uri, true, observer)
        } catch (_: SecurityException) {
            // Sin permiso todavía: se emite el valor inicial y nada más.
        }
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    private inline fun <T> safeQuery(fallback: T, block: () -> T): T =
        try { block() } catch (_: SecurityException) { fallback }
}

private fun custom(label: String?, fallback: FieldLabel): FieldLabel =
    label?.takeIf(String::isNotBlank)?.let(FieldLabel::Custom) ?: fallback

private fun phoneLabel(type: Int, label: String?): FieldLabel = when (type) {
    Phone.TYPE_MOBILE -> FieldLabel.Mobile
    Phone.TYPE_HOME -> FieldLabel.Home
    Phone.TYPE_WORK, Phone.TYPE_WORK_MOBILE -> FieldLabel.Work
    Phone.TYPE_MAIN -> FieldLabel.Main
    Phone.TYPE_FAX_HOME, Phone.TYPE_FAX_WORK, Phone.TYPE_OTHER_FAX -> FieldLabel.Fax
    Phone.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
    else -> FieldLabel.Other
}

private fun emailLabel(type: Int, label: String?): FieldLabel = when (type) {
    Email.TYPE_HOME -> FieldLabel.Home
    Email.TYPE_WORK -> FieldLabel.Work
    Email.TYPE_MOBILE -> FieldLabel.Mobile
    Email.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
    else -> FieldLabel.Other
}

private fun postalLabel(type: Int, label: String?): FieldLabel = when (type) {
    StructuredPostal.TYPE_HOME -> FieldLabel.Home
    StructuredPostal.TYPE_WORK -> FieldLabel.Work
    StructuredPostal.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
    else -> FieldLabel.Other
}

private fun websiteLabel(type: Int, label: String?): FieldLabel = when (type) {
    Website.TYPE_HOME, Website.TYPE_HOMEPAGE -> FieldLabel.Home
    Website.TYPE_WORK -> FieldLabel.Work
    Website.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
    else -> FieldLabel.Other
}

private fun eventLabel(type: Int, label: String?): FieldLabel = when (type) {
    Event.TYPE_BIRTHDAY -> FieldLabel.Birthday
    Event.TYPE_ANNIVERSARY -> FieldLabel.Anniversary
    Event.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
    else -> FieldLabel.Other
}
