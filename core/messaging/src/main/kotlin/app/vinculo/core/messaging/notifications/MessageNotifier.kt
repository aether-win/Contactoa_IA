package app.vinculo.core.messaging.notifications

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import app.vinculo.core.data.PhoneLookup
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.R
import app.vinculo.core.messaging.telephony.TelephonyStore

/** Notificaciones de mensajes nuevos con respuesta rápida y "marcar como leído". */
class MessageNotifier(
    context: Context,
    private val store: TelephonyStore,
    private val lookup: PhoneLookup,
) {
    private val app = context.applicationContext
    private val manager = NotificationManagerCompat.from(app)

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val system = app.getSystemService(NotificationManager::class.java) ?: return
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, app.getString(R.string.msg_channel_name), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = app.getString(R.string.msg_channel_description) },
        )
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, app.getString(R.string.msg_channel_alerts), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    /** Muestra (o actualiza) la notificación del hilo con sus mensajes sin leer. */
    fun notifyThread(threadId: Long) {
        if (Messaging.visibleThreadId == threadId) return // el usuario ya está viendo el chat
        val unread = store.messages(threadId).filter { it.isIncoming && !it.isRead }.takeLast(MAX_LINES)
        if (unread.isEmpty()) {
            cancel(threadId)
            return
        }
        val me = Person.Builder().setName(app.getString(R.string.msg_me)).build()
        val style = NotificationCompat.MessagingStyle(me)
        val senders = HashMap<String, Person>()
        unread.forEach { message ->
            val person = senders.getOrPut(message.address) {
                val name = lookup.findBlocking(message.address)?.name ?: message.address
                Person.Builder().setName(name).setKey(message.address).build()
            }
            val text = message.body.ifBlank { "📎" }
            style.addMessage(text, message.date, person)
        }
        if (senders.size > 1) style.isGroupConversation = true

        val notification = NotificationCompat.Builder(app, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setNumber(unread.size)
            // Contenido oculto en la pantalla de bloqueo: solo se ve "Mensajes".
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openThreadIntent(threadId))
            .addAction(replyAction(threadId))
            .addAction(markReadAction(threadId))
            .build()
        post(threadId.toInt(), notification)
    }

    fun notifyFailed(threadId: Long, address: String) {
        val name = lookup.findBlocking(address)?.name ?: address
        val notification = NotificationCompat.Builder(app, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(app.getString(R.string.msg_send_failed_title))
            .setContentText(app.getString(R.string.msg_send_failed_text, name))
            .setAutoCancel(true)
            .apply { if (threadId >= 0) setContentIntent(openThreadIntent(threadId)) }
            .build()
        post(FAILED_ID_OFFSET + threadId.toInt(), notification)
    }

    fun notifyMmsPending() {
        val notification = NotificationCompat.Builder(app, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(app.getString(R.string.msg_mms_title))
            .setStyle(NotificationCompat.BigTextStyle().bigText(app.getString(R.string.msg_mms_text)))
            .setContentText(app.getString(R.string.msg_mms_text))
            .setAutoCancel(true)
            .build()
        post(MMS_ID, notification)
    }

    fun cancel(threadId: Long) = manager.cancel(threadId.toInt())

    @SuppressLint("MissingPermission") // se comprueba areNotificationsEnabled() y se captura SecurityException
    private fun post(id: Int, notification: android.app.Notification) {
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS revocado: no se muestra nada.
        }
    }

    private fun openThreadIntent(threadId: Long): PendingIntent {
        val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: Intent().setPackage(app.packageName)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(Messaging.EXTRA_THREAD_ID, threadId)
        return PendingIntent.getActivity(
            app, threadId.toInt(), launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun replyAction(threadId: Long): NotificationCompat.Action {
        val input = RemoteInput.Builder(KEY_REPLY).setLabel(app.getString(R.string.msg_reply_hint)).build()
        val intent = Intent(app, NotificationActionReceiver::class.java)
            .setAction(NotificationActionReceiver.ACTION_REPLY)
            .putExtra(Messaging.EXTRA_THREAD_ID, threadId)
        // RemoteInput necesita un PendingIntent mutable para recibir el texto escrito.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val pending = PendingIntent.getBroadcast(app, threadId.toInt(), intent, flags)
        return NotificationCompat.Action.Builder(R.drawable.ic_stat_message, app.getString(R.string.msg_reply), pending)
            .addRemoteInput(input)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }

    private fun markReadAction(threadId: Long): NotificationCompat.Action {
        val intent = Intent(app, NotificationActionReceiver::class.java)
            .setAction(NotificationActionReceiver.ACTION_MARK_READ)
            .putExtra(Messaging.EXTRA_THREAD_ID, threadId)
        val pending = PendingIntent.getBroadcast(
            app, threadId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_stat_message, app.getString(R.string.msg_mark_read), pending)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()
    }

    companion object {
        const val CHANNEL_MESSAGES = "mensajes"
        const val CHANNEL_ALERTS = "avisos_envio"
        const val KEY_REPLY = "respuesta"
        private const val MAX_LINES = 8
        private const val FAILED_ID_OFFSET = 500_000
        private const val MMS_ID = 999_999
    }
}
