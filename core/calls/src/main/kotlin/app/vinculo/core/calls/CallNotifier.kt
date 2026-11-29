package app.vinculo.core.calls

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.vinculo.core.data.PhoneLookup

/**
 * Notificaciones de llamada: entrante (a pantalla completa con el teléfono bloqueado, con
 * Contestar/Rechazar) y en curso (con Colgar/Altavoz). Sin contenido de mensajes.
 */
internal class CallNotifier(context: Context) {
    private val app = context.applicationContext
    private val manager = NotificationManagerCompat.from(app)
    private val lookup = PhoneLookup.get(app)

    init {
        val system = app.getSystemService(NotificationManager::class.java)
        system?.createNotificationChannel(
            NotificationChannel(CHANNEL_INCOMING, app.getString(R.string.c_channel_incoming), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // el tono lo reproduce el sistema
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        system?.createNotificationChannel(
            NotificationChannel(CHANNEL_ONGOING, app.getString(R.string.c_channel_ongoing), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
            },
        )
    }

    fun update(calls: List<CallInfo>) {
        val main = CallManager.primary(calls)
        if (main == null || main.phase == CallPhase.Ended) {
            cancelAll(); return
        }
        val name = runCatching { lookup.findBlocking(main.number)?.name }.getOrNull()
            ?: main.number.ifBlank { app.getString(R.string.c_unknown) }
        if (main.phase == CallPhase.Incoming) {
            manager.cancel(ID_ONGOING)
            post(ID_INCOMING, incoming(main, name))
        } else {
            manager.cancel(ID_INCOMING)
            post(ID_ONGOING, ongoing(main, name))
        }
    }

    fun cancelAll() {
        manager.cancel(ID_INCOMING)
        manager.cancel(ID_ONGOING)
    }

    private fun screen(): PendingIntent = PendingIntent.getActivity(
        app, 0,
        Intent().setClassName(app, CallManager.IN_CALL_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(action: String, id: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        app, code,
        Intent(app, CallActionReceiver::class.java).setAction(action).putExtra(CallActionReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun incoming(call: CallInfo, name: String) = NotificationCompat.Builder(app, CHANNEL_INCOMING)
        .setSmallIcon(R.drawable.ic_stat_call)
        .setContentTitle(name)
        .setContentText(app.getString(R.string.c_incoming))
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setOngoing(true)
        .setAutoCancel(false)
        .setContentIntent(screen())
        .setFullScreenIntent(screen(), true)
        .addAction(0, app.getString(R.string.c_decline), action(CallActionReceiver.ACTION_DECLINE, call.id, 1))
        .addAction(0, app.getString(R.string.c_answer), action(CallActionReceiver.ACTION_ANSWER, call.id, 2))
        .build()

    private fun ongoing(call: CallInfo, name: String) = NotificationCompat.Builder(app, CHANNEL_ONGOING)
        .setSmallIcon(R.drawable.ic_stat_call)
        .setContentTitle(name)
        .setContentText(
            app.getString(
                when (call.phase) {
                    CallPhase.Holding -> R.string.c_on_hold
                    CallPhase.Dialing, CallPhase.Connecting, CallPhase.SelectSim -> R.string.c_dialing
                    else -> R.string.c_ongoing
                },
            ),
        )
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setUsesChronometer(call.connectedAt > 0)
        .setWhen(if (call.connectedAt > 0) call.connectedAt else System.currentTimeMillis())
        .setContentIntent(screen())
        .addAction(0, app.getString(R.string.c_speaker), action(CallActionReceiver.ACTION_SPEAKER, call.id, 3))
        .addAction(0, app.getString(R.string.c_hang_up), action(CallActionReceiver.ACTION_HANG_UP, call.id, 4))
        .build()

    @SuppressLint("MissingPermission") // se comprueba areNotificationsEnabled y se captura SecurityException
    private fun post(id: Int, notification: android.app.Notification) {
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        const val CHANNEL_INCOMING = "llamadas_entrantes"
        const val CHANNEL_ONGOING = "llamada_en_curso"
        private const val ID_INCOMING = 7101
        private const val ID_ONGOING = 7102
    }
}
