package app.vinculo.core.messaging

import android.content.Context
import app.vinculo.core.data.PhoneLookup
import app.vinculo.core.messaging.blocking.BlockingRepository
import app.vinculo.core.messaging.local.MessagingDatabase
import app.vinculo.core.messaging.notifications.MessageNotifier
import app.vinculo.core.messaging.send.SmsSender
import app.vinculo.core.messaging.sim.SimRepository
import app.vinculo.core.messaging.telephony.TelephonyStore

/**
 * Punto único de la mensajería. Los receptores del sistema y la interfaz comparten
 * las mismas instancias (los receptores no tienen acceso al contenedor de :app).
 */
class Messaging private constructor(context: Context) {
    private val app = context.applicationContext

    val lookup: PhoneLookup = PhoneLookup.get(app)
    val store = TelephonyStore(app)
    val database = MessagingDatabase.create(app)
    val sims = SimRepository(app)
    val blocking = BlockingRepository(app)
    val notifier = MessageNotifier(app, store, lookup)
    val sender = SmsSender(app, store)
    val repository = MessagingRepository(app, store, database.conversationMeta(), lookup, blocking, sims, sender, notifier)

    /** Guarda un SMS recibido, salvo que el remitente esté bloqueado, y avisa al usuario. */
    suspend fun receiveSms(address: String, body: String, sentAt: Long, subscriptionId: Int) {
        if (blocking.isBlocked(address)) return
        val threadId = store.insertIncoming(address, body, sentAt, subscriptionId) ?: return
        // Un mensaje nuevo saca la conversación del archivo.
        database.conversationMeta().ensure(threadId)
        database.conversationMeta().updateArchived(threadId, false)
        notifier.notifyThread(threadId)
    }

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
