package app.vinculo.core.data

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.RawContacts
import app.vinculo.core.model.AccountRef
import app.vinculo.core.model.ContactGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext

/** Grupos de contactos del sistema (por cuenta) y sus miembros. */
class GroupsRepository(private val resolver: ContentResolver) {

    private fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        trySend(Unit)
        runCatching { resolver.registerContentObserver(Groups.CONTENT_URI, true, observer) }
        runCatching { resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer) }
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeGroups(): Flow<List<ContactGroup>> = changes().mapLatest { loadGroups() }.flowOn(Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMemberIds(groupId: Long): Flow<Set<Long>> = changes().mapLatest { memberIds(groupId) }.flowOn(Dispatchers.IO)

    private fun loadGroups(): List<ContactGroup> = safe(emptyList()) {
        val list = ArrayList<ContactGroup>()
        resolver.query(
            Groups.CONTENT_SUMMARY_URI,
            arrayOf(Groups._ID, Groups.TITLE, Groups.ACCOUNT_NAME, Groups.ACCOUNT_TYPE, Groups.SUMMARY_COUNT, Groups.GROUP_IS_READ_ONLY, Groups.AUTO_ADD),
            "${Groups.DELETED} = 0", null, "${Groups.TITLE} COLLATE LOCALIZED ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val title = c.getString(1).orEmpty()
                // Grupos automáticos ("Mis contactos") no son útiles para el usuario.
                if (title.isBlank() || c.getInt(6) == 1 || title in HIDDEN) continue
                list += ContactGroup(
                    id = c.getLong(0), title = title, account = AccountRef(c.getString(2), c.getString(3)),
                    memberCount = c.getInt(4), readOnly = c.getInt(5) == 1,
                )
            }
        }
        list.distinctBy { it.title.lowercase() to it.account }
    }

    private fun memberIds(groupId: Long): Set<Long> = safe(emptySet()) {
        val set = HashSet<Long>()
        resolver.query(
            Data.CONTENT_URI, arrayOf(Data.CONTACT_ID),
            "${Data.MIMETYPE} = ? AND ${GroupMembership.GROUP_ROW_ID} = ?",
            arrayOf(GroupMembership.CONTENT_ITEM_TYPE, groupId.toString()), null,
        )?.use { c -> while (c.moveToNext()) set += c.getLong(0) }
        set
    }

    suspend fun create(title: String, account: AccountRef): Long? = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(Groups.TITLE, title.trim())
            put(Groups.ACCOUNT_NAME, account.name)
            put(Groups.ACCOUNT_TYPE, account.type)
            put(Groups.GROUP_VISIBLE, 1)
        }
        resolver.insert(Groups.CONTENT_URI, values)?.let(ContentUris::parseId)
    }

    suspend fun rename(groupId: Long, title: String) = withContext(Dispatchers.IO) {
        resolver.update(ContentUris.withAppendedId(Groups.CONTENT_URI, groupId), ContentValues().apply { put(Groups.TITLE, title.trim()) }, null, null)
        Unit
    }

    suspend fun delete(groupId: Long) = withContext(Dispatchers.IO) {
        resolver.delete(ContentUris.withAppendedId(Groups.CONTENT_URI, groupId), null, null)
        Unit
    }

    /** Añade contactos al grupo, preferentemente en su raw contact de la misma cuenta del grupo. */
    suspend fun addMembers(group: ContactGroup, contactIds: Collection<Long>) = withContext(Dispatchers.IO) {
        val existing = memberIds(group.id)
        val ops = ArrayList<ContentProviderOperation>()
        contactIds.filterNot { it in existing }.forEach { contactId ->
            val raw = rawContactFor(contactId, group.account) ?: return@forEach
            ops += ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValue(Data.RAW_CONTACT_ID, raw)
                .withValue(Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE)
                .withValue(GroupMembership.GROUP_ROW_ID, group.id)
                .build()
        }
        if (ops.isNotEmpty()) resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        Unit
    }

    suspend fun removeMembers(groupId: Long, contactIds: Collection<Long>) = withContext(Dispatchers.IO) {
        if (contactIds.isEmpty()) return@withContext
        resolver.delete(
            Data.CONTENT_URI,
            "${Data.MIMETYPE} = ? AND ${GroupMembership.GROUP_ROW_ID} = ? AND ${Data.CONTACT_ID} IN (${contactIds.joinToString(",")})",
            arrayOf(GroupMembership.CONTENT_ITEM_TYPE, groupId.toString()),
        )
        Unit
    }

    private fun rawContactFor(contactId: Long, account: AccountRef): Long? {
        var fallback: Long? = null
        resolver.query(
            RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
            "${RawContacts.CONTACT_ID} = ? AND ${RawContacts.DELETED} = 0", arrayOf(contactId.toString()), null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == account.name && c.getString(2) == account.type) return c.getLong(0)
                if (fallback == null) fallback = c.getLong(0)
            }
        }
        return fallback
    }

    private inline fun <T> safe(fallback: T, block: () -> T): T =
        try { block() } catch (_: SecurityException) { fallback }

    private companion object {
        val HIDDEN = setOf("My Contacts", "Starred in Android")
    }
}
