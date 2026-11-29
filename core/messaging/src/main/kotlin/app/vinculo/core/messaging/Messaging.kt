package app.vinculo.core.messaging

import android.content.Context
import app.vinculo.core.data.PhoneLookup
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.messaging.backup.MessageBackup
import app.vinculo.core.messaging.blocking.BlockingRepository
import app.vinculo.core.messaging.local.MessagingDatabase
import app.vinculo.core.messaging.local.PendingMms
import app.vinculo.core.messaging.notifications.MessageNotifier
import app.vinculo.core.messaging.receive.MmsDownloader
import app.vinculo.core.messaging.send.MmsSender
import app.vinculo.core.messaging.send.SmsSender
import app.vinculo.core.messaging.sim.SimRepository
import app.vinculo.core.messaging.telephony.MmsStore
import app.vinculo.core.messaging.telephony.TelephonyStore
import app.vinculo.core.mmspdu.MessageType
import app.vinculo.core.mmspdu.PduReader
import app.vinculo.core.mmspdu.PduWriter
import java.io.File
import kotlinx.coroutines.flow.first

/**
 * Punto único de la mensajería. Los receptores del sistema y la interfaz comparten
 * las mismas instancias (los receptores no tienen acceso al contenedor de :app).
 */
class Messaging private constructor(context: Context) {
    private val app = context.applicationContext

    val lookup: PhoneLookup = PhoneLookup.get(app)
    val settings = SettingsRepository(app)
    val store = TelephonyStore(app)
    val mmsStore = MmsStore(app)
    val database = MessagingDatabase.create(app)
    val sims = SimRepository(app)
    val blocking = BlockingRepository(app)
    val notifier = MessageNotifier(app, store, lookup, database.conversationMeta(), settings, database.quickReplies())
    val sender = SmsSender(app, store)
    val mmsSender = MmsSender(app, mmsStore)
    val backup = MessageBackup(app)
    private val downloader = MmsDownloader(app, database.pendingMms(), mmsSender)
    val repository = MessagingRepository(
        context = app,
        store = store,
        meta = database.conversationMeta(),
        lookup = lookup,
        blocking = blocking,
        sims = sims,
        sender = sender,
        notifier = notifier,
        mmsSender = mmsSender,
        database = database,
        settings = settings,
        downloader = downloader,
    )

    /** Guarda un SMS recibido, salvo que el remitente esté bloqueado, y avisa al usuario. */
    suspend fun receiveSms(address: String, body: String, sentAt: Long, subscriptionId: Int) {
        if (blocking.isBlocked(address)) return
        val threadId = store.insertIncoming(address, body, sentAt, subscriptionId) ?: return
        onIncoming(threadId)
    }

    /** Aviso de MMS: se registra como pendiente y se pide la descarga al sistema. */
    suspend fun onMmsNotification(data: ByteArray, subscriptionId: Int) {
        val pdu = runCatching { PduReader.read(data) }.getOrNull() ?: return
        val h = pdu.headers
        if (h.messageType != MessageType.NOTIFICATION_IND) return // informes de entrega/lectura: se ignoran
        val location = h.contentLocation ?: return
        val transaction = h.transactionId ?: location
        val from = h.from
        if (from != null && blocking.isBlocked(from)) return
        if (database.pendingMms().get(transaction) != null) return // aviso repetido
        val item = PendingMms(
            transactionId = transaction,
            contentLocation = location,
            sender = from,
            subscriptionId = subscriptionId,
            sizeBytes = h.messageSize,
            expiresAtSeconds = h.expiry,
        )
        database.pendingMms().upsert(item)
        downloader.download(item)
    }

    /** Descarga terminada: se guarda el MMS en el sistema y se confirma al operador. */
    suspend fun onMmsDownloaded(transactionId: String, file: File?) {
        val item = database.pendingMms().get(transactionId) ?: return
        val pdu = file?.let { f -> runCatching { PduReader.read(f.readBytes()) }.getOrNull() }
        if (pdu == null || pdu.headers.messageType != MessageType.RETRIEVE_CONF) {
            // Sin datos móviles o error del operador: queda pendiente para reintentar.
            database.pendingMms().upsert(item.copy(downloading = false))
            notifier.notifyMmsPending(item.sender)
            return
        }
        // Números propios: los que expone la SIM (con permiso) y el que el usuario escribió en Ajustes.
        val manual = settings.settings.first().myNumber
        val selfNumbers = (sims.ownNumbers() + manual + settings.settings.first().simNumbers.values).filter(String::isNotBlank).distinct()
        val threadId = mmsStore.persistIncoming(pdu, item.subscriptionId, selfNumbers)
        database.pendingMms().delete(transactionId)
        mmsSender.sendControlPdu(PduWriter.notifyResponse(pdu.headers.transactionId ?: transactionId), item.subscriptionId)
        threadId?.let { onIncoming(it) }
    }

    /** Reintenta todas las descargas de MMS pendientes. */
    suspend fun retryPendingMms() {
        database.pendingMms().all().filterNot { it.downloading }.forEach { downloader.download(it) }
    }

    private suspend fun onIncoming(threadId: Long) {
        // Un mensaje nuevo saca la conversación del archivo.
        database.conversationMeta().ensure(threadId)
        database.conversationMeta().updateArchived(threadId, false)
        notifier.notifyThread(threadId)
    }

    suspend fun deliveryReports(): Boolean = settings.settings.first().deliveryReports

    companion object {
        /** Extra con el que las notificaciones abren un chat concreto. */
        const val EXTRA_THREAD_ID = "app.vinculo.extra.THREAD_ID"

        /** Hilo abierto en pantalla (para no notificar lo que el usuario ya ve). */
        @Volatile var visibleThreadId: Long? = null

        @Volatile private var instance: Messaging? = null

        fun get(context: Context): Messaging =
            instance ?: synchronized(this) {
                instance ?: Messaging(context).also { instance = it }
            }
    }
}
