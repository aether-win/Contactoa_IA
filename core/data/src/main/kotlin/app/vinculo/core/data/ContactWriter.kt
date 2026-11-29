package app.vinculo.core.data

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.database.Cursor
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import app.vinculo.core.model.AccountRef
import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.DraftField
import app.vinculo.core.model.FieldLabel
import app.vinculo.core.model.PhotoChange
import android.provider.ContactsContract.CommonDataKinds.Organization as OrgKind

/**
 * Conversión entre [ContactDraft] y las filas de ContactsContract:
 * lectura para editar/exportar y operaciones por lotes para guardar/importar.
 */
internal object ContactWriter {

    private val PROJECTION = arrayOf(
        Data._ID, Data.CONTACT_ID, Data.RAW_CONTACT_ID, Data.MIMETYPE,
        Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4, Data.DATA5, Data.DATA6, Data.DATA15,
    )

    // ------------------------------------------------------------------ lectura

    /** Borradores de [ids] (o de todos si es null), indexados por id de contacto. */
    fun loadDrafts(resolver: ContentResolver, ids: Collection<Long>?, withIds: Boolean): Map<Long, ContactDraft> {
        val selection = ids?.takeIf { it.isNotEmpty() }?.let { "${Data.CONTACT_ID} IN (${it.joinToString(",")})" }
        val builders = LinkedHashMap<Long, Builder>()
        resolver.query(Data.CONTENT_URI, PROJECTION, selection, null, "${Data.CONTACT_ID}, ${Data.RAW_CONTACT_ID}, ${Data.IS_SUPER_PRIMARY} DESC")
            ?.use { c -> while (c.moveToNext()) builders.getOrPut(c.getLong(1)) { Builder(c.getLong(1), c.getLong(2)) }.add(c) }
        val accounts = rawAccounts(resolver, builders.values.map { it.rawId })
        return builders.mapValues { (_, b) -> b.build(accounts[b.rawId] ?: AccountRef.Local, withIds) }
    }

    private fun rawAccounts(resolver: ContentResolver, rawIds: List<Long>): Map<Long, AccountRef> {
        if (rawIds.isEmpty()) return emptyMap()
        val map = HashMap<Long, AccountRef>()
        rawIds.chunked(500).forEach { chunk ->
            resolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
                "${RawContacts._ID} IN (${chunk.joinToString(",")})", null, null,
            )?.use { c -> while (c.moveToNext()) map[c.getLong(0)] = AccountRef(c.getString(1), c.getString(2)) }
        }
        return map
    }

    private class Builder(val contactId: Long, val rawId: Long) {
        var draft = ContactDraft(contactId = contactId, rawContactId = rawId)
        val ids = HashSet<Long>()
        private val seen = HashSet<String>()

        fun add(c: Cursor) {
            val dataId = c.getLong(0)
            val mime = c.getString(3)
            val d1 = c.getString(4)?.trim().orEmpty()
            val type = if (c.isNull(5)) -1 else c.getInt(5)
            val label = c.getString(6)
            fun field(l: FieldLabel) = DraftField(d1, l, dataId)
            // Datos repetidos entre cuentas enlazadas: se muestran una sola vez.
            if (mime != Photo.CONTENT_ITEM_TYPE && mime != StructuredName.CONTENT_ITEM_TYPE && !seen.add("$mime|${d1.lowercase()}")) return
            when (mime) {
                StructuredName.CONTENT_ITEM_TYPE -> if (draft.nameDataId == null) {
                    draft = draft.copy(
                        nameDataId = dataId,
                        given = c.getString(5).orEmpty(), family = c.getString(6).orEmpty(),
                        prefix = c.getString(7).orEmpty(), middle = c.getString(8).orEmpty(), suffix = c.getString(9).orEmpty(),
                    )
                    if (draft.given.isBlank() && draft.family.isBlank() && d1.isNotBlank()) draft = draft.copy(given = d1)
                    ids += dataId
                }
                Phone.CONTENT_ITEM_TYPE -> if (d1.isNotEmpty()) { draft = draft.copy(phones = draft.phones + field(Labels.phone(type, label))); ids += dataId }
                Email.CONTENT_ITEM_TYPE -> if (d1.isNotEmpty()) { draft = draft.copy(emails = draft.emails + field(Labels.email(type, label))); ids += dataId }
                StructuredPostal.CONTENT_ITEM_TYPE -> if (d1.isNotEmpty()) { draft = draft.copy(addresses = draft.addresses + field(Labels.postal(type, label))); ids += dataId }
                Website.CONTENT_ITEM_TYPE -> if (d1.isNotEmpty()) { draft = draft.copy(websites = draft.websites + field(Labels.website(type, label))); ids += dataId }
                Event.CONTENT_ITEM_TYPE -> if (d1.isNotEmpty()) { draft = draft.copy(events = draft.events + field(Labels.event(type, label))); ids += dataId }
                Nickname.CONTENT_ITEM_TYPE -> if (draft.nicknameDataId == null && d1.isNotEmpty()) {
                    draft = draft.copy(nicknameDataId = dataId, nickname = d1); ids += dataId
                }
                Note.CONTENT_ITEM_TYPE -> if (draft.noteDataId == null && d1.isNotEmpty()) {
                    draft = draft.copy(noteDataId = dataId, note = d1); ids += dataId
                }
                OrgKind.CONTENT_ITEM_TYPE -> if (draft.organizationDataId == null) {
                    draft = draft.copy(organizationDataId = dataId, company = d1, title = c.getString(7).orEmpty()); ids += dataId
                }
                Photo.CONTENT_ITEM_TYPE -> if (draft.photoDataId == null) {
                    val blob = runCatching { c.getBlob(10) }.getOrNull()
                    if (blob != null && blob.isNotEmpty()) { draft = draft.copy(photoDataId = dataId, currentPhoto = blob); ids += dataId }
                }
            }
        }

        fun build(account: AccountRef, withIds: Boolean): ContactDraft =
            if (withIds) draft.copy(account = account, originalDataIds = ids)
            else draft.copy(
                contactId = null, rawContactId = null, account = account, nameDataId = null, nicknameDataId = null,
                organizationDataId = null, noteDataId = null, photoDataId = null,
                phones = draft.phones.map { it.copy(dataId = null) }, emails = draft.emails.map { it.copy(dataId = null) },
                addresses = draft.addresses.map { it.copy(dataId = null) }, websites = draft.websites.map { it.copy(dataId = null) },
                events = draft.events.map { it.copy(dataId = null) },
            )
    }

    // ------------------------------------------------------------------ escritura

    /**
     * Operaciones para guardar [d]. Si es nuevo, la primera operación crea el raw contact en
     * [d].account y las demás la referencian con [backRef] (su índice dentro del lote).
     */
    fun operations(d: ContactDraft, backRef: Int = 0): List<ContentProviderOperation> {
        val ops = ArrayList<ContentProviderOperation>()
        val isNew = d.rawContactId == null
        if (isNew) {
            ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, d.account.type)
                .withValue(RawContacts.ACCOUNT_NAME, d.account.name)
                .build()
        }
        val kept = HashSet<Long>()

        fun insert(mime: String, values: Map<String, Any?>) {
            val b = ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.MIMETYPE, mime)
            if (isNew) b.withValueBackReference(Data.RAW_CONTACT_ID, backRef) else b.withValue(Data.RAW_CONTACT_ID, d.rawContactId)
            values.forEach { (k, v) -> b.withValue(k, v) }
            ops += b.build()
        }

        fun upsert(dataId: Long?, mime: String, values: Map<String, Any?>) {
            if (dataId != null && !isNew) {
                kept += dataId
                val b = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Data.CONTENT_URI, dataId))
                values.forEach { (k, v) -> b.withValue(k, v) }
                ops += b.build()
            } else {
                insert(mime, values)
            }
        }

        val hasName = listOf(d.prefix, d.given, d.middle, d.family, d.suffix).any(String::isNotBlank)
        if (hasName) {
            upsert(
                d.nameDataId, StructuredName.CONTENT_ITEM_TYPE,
                mapOf(
                    StructuredName.DISPLAY_NAME to d.displayName,
                    StructuredName.GIVEN_NAME to d.given.trim().ifEmpty { null },
                    StructuredName.FAMILY_NAME to d.family.trim().ifEmpty { null },
                    StructuredName.MIDDLE_NAME to d.middle.trim().ifEmpty { null },
                    StructuredName.PREFIX to d.prefix.trim().ifEmpty { null },
                    StructuredName.SUFFIX to d.suffix.trim().ifEmpty { null },
                ),
            )
        }
        if (d.nickname.isNotBlank()) upsert(d.nicknameDataId, Nickname.CONTENT_ITEM_TYPE, mapOf(Nickname.NAME to d.nickname.trim()))
        if (d.company.isNotBlank() || d.title.isNotBlank()) {
            upsert(
                d.organizationDataId, OrgKind.CONTENT_ITEM_TYPE,
                mapOf(OrgKind.COMPANY to d.company.trim(), OrgKind.TITLE to d.title.trim(), OrgKind.TYPE to OrgKind.TYPE_WORK),
            )
        }
        if (d.note.isNotBlank()) upsert(d.noteDataId, Note.CONTENT_ITEM_TYPE, mapOf(Note.NOTE to d.note.trim()))

        d.phones.filter { it.value.isNotBlank() }.forEach { f ->
            val (type, label) = Labels.phoneType(f.label)
            upsert(f.dataId, Phone.CONTENT_ITEM_TYPE, mapOf(Phone.NUMBER to f.value.trim(), Phone.TYPE to type, Phone.LABEL to label))
        }
        d.emails.filter { it.value.isNotBlank() }.forEach { f ->
            val (type, label) = Labels.emailType(f.label)
            upsert(f.dataId, Email.CONTENT_ITEM_TYPE, mapOf(Email.ADDRESS to f.value.trim(), Email.TYPE to type, Email.LABEL to label))
        }
        d.addresses.filter { it.value.isNotBlank() }.forEach { f ->
            val (type, label) = Labels.postalType(f.label)
            upsert(
                f.dataId, StructuredPostal.CONTENT_ITEM_TYPE,
                mapOf(StructuredPostal.FORMATTED_ADDRESS to f.value.trim(), StructuredPostal.TYPE to type, StructuredPostal.LABEL to label),
            )
        }
        d.websites.filter { it.value.isNotBlank() }.forEach { f ->
            upsert(f.dataId, Website.CONTENT_ITEM_TYPE, mapOf(Website.URL to f.value.trim(), Website.TYPE to Website.TYPE_OTHER))
        }
        d.events.filter { it.value.isNotBlank() }.forEach { f ->
            val (type, label) = Labels.eventType(f.label)
            upsert(f.dataId, Event.CONTENT_ITEM_TYPE, mapOf(Event.START_DATE to f.value.trim(), Event.TYPE to type, Event.LABEL to label))
        }

        when (val photo = d.photoChange) {
            is PhotoChange.Set -> upsert(d.photoDataId, Photo.CONTENT_ITEM_TYPE, mapOf(Photo.PHOTO to photo.jpeg))
            PhotoChange.Unchanged -> d.photoDataId?.let { kept += it }
            PhotoChange.Remove -> Unit // al no marcarla como conservada, se borra abajo
        }

        // Lo que existía y el usuario quitó se elimina.
        if (!isNew) {
            (d.originalDataIds - kept).forEach { id ->
                ops += ContentProviderOperation.newDelete(ContentUris.withAppendedId(Data.CONTENT_URI, id)).build()
            }
        }
        return ops
    }

    /** id de contacto de un raw contact recién creado. */
    fun contactIdOfRaw(resolver: ContentResolver, rawId: Long): Long? =
        resolver.query(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), arrayOf(RawContacts.CONTACT_ID), null, null, null)
            ?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }

    const val AUTHORITY = ContactsContract.AUTHORITY
}

/** Traducción entre los tipos numéricos de Android y [FieldLabel]. */
internal object Labels {
    private fun custom(label: String?, fallback: FieldLabel): FieldLabel =
        label?.takeIf(String::isNotBlank)?.let(FieldLabel::Custom) ?: fallback

    fun phone(type: Int, label: String?): FieldLabel = when (type) {
        Phone.TYPE_MOBILE -> FieldLabel.Mobile
        Phone.TYPE_HOME -> FieldLabel.Home
        Phone.TYPE_WORK, Phone.TYPE_WORK_MOBILE -> FieldLabel.Work
        Phone.TYPE_MAIN -> FieldLabel.Main
        Phone.TYPE_FAX_HOME, Phone.TYPE_FAX_WORK, Phone.TYPE_OTHER_FAX -> FieldLabel.Fax
        Phone.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
        else -> FieldLabel.Other
    }

    fun email(type: Int, label: String?): FieldLabel = when (type) {
        Email.TYPE_HOME -> FieldLabel.Home
        Email.TYPE_WORK -> FieldLabel.Work
        Email.TYPE_MOBILE -> FieldLabel.Mobile
        Email.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
        else -> FieldLabel.Other
    }

    fun postal(type: Int, label: String?): FieldLabel = when (type) {
        StructuredPostal.TYPE_HOME -> FieldLabel.Home
        StructuredPostal.TYPE_WORK -> FieldLabel.Work
        StructuredPostal.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
        else -> FieldLabel.Other
    }

    fun website(type: Int, label: String?): FieldLabel = when (type) {
        Website.TYPE_HOME, Website.TYPE_HOMEPAGE -> FieldLabel.Home
        Website.TYPE_WORK -> FieldLabel.Work
        Website.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
        else -> FieldLabel.Other
    }

    fun event(type: Int, label: String?): FieldLabel = when (type) {
        Event.TYPE_BIRTHDAY -> FieldLabel.Birthday
        Event.TYPE_ANNIVERSARY -> FieldLabel.Anniversary
        Event.TYPE_CUSTOM -> custom(label, FieldLabel.Other)
        else -> FieldLabel.Other
    }

    fun phoneType(l: FieldLabel): Pair<Int, String?> = when (l) {
        FieldLabel.Mobile -> Phone.TYPE_MOBILE to null
        FieldLabel.Home -> Phone.TYPE_HOME to null
        FieldLabel.Work -> Phone.TYPE_WORK to null
        FieldLabel.Main -> Phone.TYPE_MAIN to null
        FieldLabel.Fax -> Phone.TYPE_FAX_HOME to null
        is FieldLabel.Custom -> Phone.TYPE_CUSTOM to l.text
        else -> Phone.TYPE_OTHER to null
    }

    fun emailType(l: FieldLabel): Pair<Int, String?> = when (l) {
        FieldLabel.Home -> Email.TYPE_HOME to null
        FieldLabel.Work -> Email.TYPE_WORK to null
        FieldLabel.Mobile -> Email.TYPE_MOBILE to null
        is FieldLabel.Custom -> Email.TYPE_CUSTOM to l.text
        else -> Email.TYPE_OTHER to null
    }

    fun postalType(l: FieldLabel): Pair<Int, String?> = when (l) {
        FieldLabel.Home -> StructuredPostal.TYPE_HOME to null
        FieldLabel.Work -> StructuredPostal.TYPE_WORK to null
        is FieldLabel.Custom -> StructuredPostal.TYPE_CUSTOM to l.text
        else -> StructuredPostal.TYPE_OTHER to null
    }

    fun eventType(l: FieldLabel): Pair<Int, String?> = when (l) {
        FieldLabel.Birthday -> Event.TYPE_BIRTHDAY to null
        FieldLabel.Anniversary -> Event.TYPE_ANNIVERSARY to null
        is FieldLabel.Custom -> Event.TYPE_CUSTOM to l.text
        else -> Event.TYPE_OTHER to null
    }
}
