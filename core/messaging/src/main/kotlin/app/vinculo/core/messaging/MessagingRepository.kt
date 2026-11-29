package app.vinculo.core.messaging

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import app.vinculo.core.data.PhoneLookup
import app.vinculo.core.messaging.blocking.BlockingRepository
import app.vinculo.core.messaging.local.ConversationMetaDao
import app.vinculo.core.messaging.model.Conversation
import app.vinculo.core.messaging.model.Message
import app.vinculo.core.messaging.model.MessageHit
import app.vinculo.core.messaging.model.Participant
import app.vinculo.core.messaging.model.SimCard
import app.vinculo.core.messaging.notifications.MessageNotifier
import app.vinculo.core.messaging.send.SmsSender
import app.vinculo.core.messaging.sim.SimRepository
import app.vinculo.core.messaging.telephony.TelephonyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext

/** Lo que la interfaz de mensajería necesita, en forma de flujos que se actualizan solos. */
class MessagingRepository internal constructor(
    context: Context,
    private val store: TelephonyStore,
    private val meta: ConversationMetaDao,
    private val lookup: PhoneLookup,
    private val blocking: BlockingRepository,
    private val sims: SimRepository,
    private val sender: SmsSender,
    private val notifier: MessageNotifier,
) {
    private val resolver = context.applicationContext.contentResolver

    /** Emite al empezar y cada vez que cambian SMS/MMS o la agenda (nombres y fotos). */
    private fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        trySend(Unit)
        runCatching { resolver.registerContentObserver(TelephonyStore.CHANGES_URI, true, observer) }
        runCatching { resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer) }
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeConversations(): Flow<List<Conversation>> {
        val rows = changes().mapLatest { store.threads() to store.unreadCounts() }.flowOn(Dispatchers.IO)
        return combine(rows, meta.observeAll()) { (threads, unread), metas ->
            val byThread = metas.associateBy { it.threadId }
            threads.map { row ->
                val m = byThread[row.threadId]
                Conversation(
                    threadId = row.threadId,
                    participants = row.addresses.map { participant(it) },
                    snippet = row.snippet,
                    date = row.date,
                    unreadCount = unread[row.threadId] ?: 0,
                    isArchived = m?.archived == true,
                    isPinned = m?.pinned == true,
                    draft = m?.draft?.takeIf(String::isNotBlank),
                )
            }.sortedWith(compareByDescending<Conversation> { it.isPinned }.thenByDescending { it.date })
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMessages(threadId: Long): Flow<List<Message>> =
        changes().mapLatest { store.messages(threadId) }.flowOn(Dispatchers.IO)

    suspend fun participants(threadId: Long): List<Participant> = withContext(Dispatchers.IO) {
        store.addressesOf(threadId).map { participant(it) }
    }

    suspend fun participantFor(address: String): Participant = withContext(Dispatchers.IO) { participant(address) }

    private fun participant(address: String): Participant {
        val match = lookup.findBlocking(address)
        return Participant(
            address = address,
            contactId = match?.contactId,
            lookupKey = match?.lookupKey,
            name = match?.name,
            photoUri = match?.photoThumbUri,
        )
    }

    suspend fun threadIdFor(address: String): Long = withContext(Dispatchers.IO) { store.threadIdFor(setOf(address)) }

    suspend fun send(threadId: Long, body: String, subscriptionId: Int): Result<Long> {
        val addresses = withContext(Dispatchers.IO) { store.addressesOf(threadId) }
        val result = sender.send(addresses, body, subscriptionId)
        if (result.isSuccess) saveDraft(threadId, null)
        return result
    }

    /** Reintenta un SMS fallido: se borra el intento anterior y se envía de nuevo. */
    suspend fun retry(message: Message, subscriptionId: Int): Result<Long> {
        withContext(Dispatchers.IO) { store.deleteMessage(message) }
        return sender.send(listOf(message.address), message.body, subscriptionId)
    }

    suspend fun markRead(threadId: Long) = withContext(Dispatchers.IO) {
        store.markThreadRead(threadId)
        notifier.cancel(threadId)
        Unit
    }

    suspend fun draft(threadId: Long): String? = meta.get(threadId)?.draft

    suspend fun saveDraft(threadId: Long, text: String?) {
        meta.ensure(threadId)
        meta.updateDraft(threadId, text?.takeIf(String::isNotBlank))
    }

    suspend fun setArchived(threadId: Long, archived: Boolean) {
        meta.ensure(threadId)
        meta.updateArchived(threadId, archived)
    }

    suspend fun setPinned(threadId: Long, pinned: Boolean) {
        meta.ensure(threadId)
        meta.updatePinned(threadId, pinned)
    }

    suspend fun deleteConversation(threadId: Long) {
        withContext(Dispatchers.IO) { store.deleteThread(threadId) }
        meta.delete(threadId)
    }

    suspend fun deleteMessage(message: Message) = withContext(Dispatchers.IO) { store.deleteMessage(message) }

    suspend fun searchMessages(query: String): List<MessageHit> = withContext(Dispatchers.IO) {
        if (query.isBlank()) emptyList()
        else store.search(query.trim()).map { MessageHit(it, participant(it.address)) }
    }

    suspend fun block(address: String): Boolean = withContext(Dispatchers.IO) { blocking.block(address) }
    suspend fun unblock(address: String): Boolean = withContext(Dispatchers.IO) { blocking.unblock(address) }
    suspend fun isBlocked(address: String): Boolean = withContext(Dispatchers.IO) { blocking.isBlocked(address) }

    suspend fun sims(): List<SimCard> = withContext(Dispatchers.IO) { sims.activeSims() }
    fun defaultSubscriptionId(): Int = sims.defaultSmsSubscriptionId()
}
