package app.vinculo.core.messaging

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import app.vinculo.core.data.PhoneLookup
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.messaging.blocking.BlockingRepository
import app.vinculo.core.messaging.local.ConversationMetaDao
import app.vinculo.core.messaging.local.MessagingDatabase
import app.vinculo.core.messaging.local.PendingMms
import app.vinculo.core.messaging.local.QuickReply
import app.vinculo.core.messaging.local.ScheduledMessage
import app.vinculo.core.messaging.model.Conversation
import app.vinculo.core.messaging.model.Message
import app.vinculo.core.messaging.model.MessageHit
import app.vinculo.core.messaging.model.Participant
import app.vinculo.core.messaging.model.SimCard
import app.vinculo.core.messaging.notifications.MessageNotifier
import app.vinculo.core.messaging.receive.MmsDownloader
import app.vinculo.core.messaging.scheduling.ExactSchedule
import app.vinculo.core.messaging.scheduling.ScheduledSendWorker
import app.vinculo.core.messaging.send.Attachment
import app.vinculo.core.messaging.send.MmsSender
import app.vinculo.core.messaging.send.SmsSender
import app.vinculo.core.messaging.sim.SimRepository
import app.vinculo.core.messaging.telephony.TelephonyStore
import app.vinculo.core.messaging.role.SmsRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext

/** Lo que la interfaz de mensajería necesita, en forma de flujos que se actualizan solos. */
/** Resultado de [MessagingRepository.markAllRead]. */
sealed interface MarkAllReadResult {
    /** Se marcaron [conversations] conversaciones y el proveedor lo confirma. */
    data class Done(val conversations: Int) : MarkAllReadResult
    data object NothingUnread : MarkAllReadResult
    /** Nexora no es la app de SMS predeterminada: Android no permite cambiar el estado de lectura. */
    data object NeedsDefaultSmsApp : MarkAllReadResult
    /** El sistema rechazó el cambio o quedaron [remaining] conversaciones sin leer. */
    data class Failed(val remaining: Int) : MarkAllReadResult
}

class MessagingRepository internal constructor(
    context: Context,
    private val store: TelephonyStore,
    private val meta: ConversationMetaDao,
    private val lookup: PhoneLookup,
    private val blocking: BlockingRepository,
    private val sims: SimRepository,
    private val sender: SmsSender,
    private val notifier: MessageNotifier,
    private val mmsSender: MmsSender,
    private val database: MessagingDatabase,
    private val settings: SettingsRepository,
    private val downloader: MmsDownloader,
) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver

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

    // ------------------------------------------------------------------ lectura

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
                    isLocked = m?.locked == true,
                )
            }.sortedWith(compareByDescending<Conversation> { it.isPinned }.thenByDescending { it.date })
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMessages(threadId: Long): Flow<List<Message>> =
        changes().mapLatest { store.messages(threadId) }.flowOn(Dispatchers.IO)

    fun observePendingMms(): Flow<List<PendingMms>> = database.pendingMms().observeAll()

    fun observeScheduled(threadId: Long): Flow<List<ScheduledMessage>> = database.scheduled().observeForThread(threadId)

    fun observeQuickReplies(): Flow<List<QuickReply>> = database.quickReplies().observeAll()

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

    suspend fun threadIdFor(addresses: Set<String>): Long = withContext(Dispatchers.IO) { store.threadIdFor(addresses) }

    // ------------------------------------------------------------------ envío

    /** Envía al hilo. SMS si es 1 a 1 y sin adjuntos; MMS si hay adjuntos o es un grupo. */
    suspend fun send(
        threadId: Long,
        body: String,
        subscriptionId: Int,
        attachments: List<Attachment> = emptyList(),
    ): Result<Long> {
        val addresses = withContext(Dispatchers.IO) { store.addressesOf(threadId) }
        val reports = settings.settings.first().deliveryReports
        val result = if (attachments.isEmpty() && addresses.size <= 1) {
            sender.send(addresses, body, subscriptionId, reports)
        } else {
            mmsSender.send(addresses, body, attachments, subscriptionId, reports)
        }
        if (result.isSuccess) saveDraft(threadId, null)
        return result
    }

    /** Reintenta un mensaje fallido: se envía de nuevo y se borra el intento anterior. */
    suspend fun retry(message: Message, subscriptionId: Int): Result<Long> {
        val reports = settings.settings.first().deliveryReports
        return if (message.isMms) {
            val result = mmsSender.resend(message.id, subscriptionId, reports)
            if (result.isSuccess) withContext(Dispatchers.IO) { store.deleteMessage(message) }
            result
        } else {
            withContext(Dispatchers.IO) { store.deleteMessage(message) }
            sender.send(listOf(message.address), message.body, subscriptionId, reports)
        }
    }

    suspend fun retryPendingMms() {
        database.pendingMms().all().filterNot { it.downloading }.forEach { downloader.download(it) }
    }

    fun maxMmsSize(subscriptionId: Int): Int = mmsSender.maxMessageSize(subscriptionId)

    // ------------------------------------------------------------------ programados

    suspend fun schedule(threadId: Long, body: String, sendAt: Long, subscriptionId: Int): Long {
        val id = database.scheduled().insert(
            ScheduledMessage(threadId = threadId, body = body, sendAt = sendAt, subscriptionId = subscriptionId),
        )
        ScheduledSendWorker.schedule(app, id, sendAt) // respaldo (sobrevive a reinicios)
        ExactSchedule.set(app, id, sendAt) // hora exacta, si el usuario lo permitió
        saveDraft(threadId, null)
        return id
    }

    suspend fun cancelScheduled(id: Long) {
        ScheduledSendWorker.cancel(app, id)
        ExactSchedule.cancel(app, id)
        database.scheduled().delete(id)
    }

    // ------------------------------------------------------------------ respuestas rápidas

    suspend fun addQuickReply(text: String) {
        val dao = database.quickReplies()
        dao.insert(QuickReply(text = text.trim(), position = dao.count()))
    }

    suspend fun deleteQuickReply(id: Long) = database.quickReplies().delete(id)

    /** Respuestas iniciales la primera vez. */
    suspend fun seedQuickReplies(defaults: List<String>) {
        val dao = database.quickReplies()
        if (dao.count() == 0) defaults.forEachIndexed { i, t -> dao.insert(QuickReply(text = t, position = i)) }
    }

    // ------------------------------------------------------------------ estado de conversación

    suspend fun markRead(threadId: Long) = withContext(Dispatchers.IO) {
        store.markThreadRead(threadId)
        notifier.cancel(threadId)
        Unit
    }

    /**
     * «Marcar todos como leídos». Solo la app de SMS predeterminada puede escribir en el proveedor,
     * así que sin el rol no se toca nada y se informa. El resultado se comprueba releyendo los no
     * leídos: no se da por hecho lo que el sistema no confirma.
     */
    suspend fun markAllRead(): MarkAllReadResult = withContext(Dispatchers.IO) {
        if (!SmsRole.isHeld(app)) return@withContext MarkAllReadResult.NeedsDefaultSmsApp
        val before = store.unreadCounts()
        if (before.isEmpty()) return@withContext MarkAllReadResult.NothingUnread
        store.markAllRead() ?: return@withContext MarkAllReadResult.Failed(before.size)
        val after = store.unreadCounts()
        (before.keys - after.keys).forEach { notifier.cancel(it) }
        if (after.isEmpty()) MarkAllReadResult.Done(before.size) else MarkAllReadResult.Failed(after.size)
    }

    suspend fun draft(threadId: Long): String? = meta.get(threadId)?.draft

    suspend fun isLocked(threadId: Long): Boolean = meta.get(threadId)?.locked == true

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

    suspend fun setLocked(threadId: Long, locked: Boolean) {
        meta.ensure(threadId)
        meta.updateLocked(threadId, locked)
    }

    suspend fun deleteConversation(threadId: Long) {
        withContext(Dispatchers.IO) { store.deleteThread(threadId) }
        meta.delete(threadId)
        notifier.cancel(threadId)
    }

    suspend fun deleteMessage(message: Message) = withContext(Dispatchers.IO) { store.deleteMessage(message) }

    suspend fun searchMessages(query: String): List<MessageHit> = withContext(Dispatchers.IO) {
        if (query.isBlank()) emptyList()
        else store.search(query.trim()).map { MessageHit(it, participant(it.address)) }
    }

    // ------------------------------------------------------------------ bloqueo y SIM

    suspend fun block(address: String): Boolean = withContext(Dispatchers.IO) { blocking.block(address) }
    suspend fun unblock(address: String): Boolean = withContext(Dispatchers.IO) { blocking.unblock(address) }
    suspend fun isBlocked(address: String): Boolean = withContext(Dispatchers.IO) { blocking.isBlocked(address) }
    suspend fun blockedNumbers(): List<String> = withContext(Dispatchers.IO) { blocking.blockedNumbers() }

    suspend fun sims(): List<SimCard> = withContext(Dispatchers.IO) { sims.activeSims() }
    fun defaultSubscriptionId(): Int = sims.defaultSmsSubscriptionId()
    fun simPermissionNeeded(): Boolean = sims.needsPermissionToChoose()
    /** Números propios que exponen las SIM (necesita READ_PHONE_NUMBERS; puede estar vacío). */
    suspend fun ownNumbers(): List<String> = withContext(Dispatchers.IO) { sims.ownNumbers() }
}
