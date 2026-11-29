package app.vinculo.core.calls

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import app.vinculo.core.data.PhoneLookup
import app.vinculo.core.model.PhoneNumbers

/**
 * Notificaciones de llamada.
 *  - Entrante «de aviso» (canal de prioridad alta, estilo de llamada del sistema, pantalla
 *    completa si el teléfono está bloqueado): cuando Nexora no puede o no debe dibujar su
 *    propia ventana.
 *  - Entrante «discreta» (canal silencioso): cuando ya se ve la pantalla, la tarjeta o la
 *    cápsula de Nexora; queda en la barra para volver a la llamada.
 *  - En curso, con Colgar y Altavoz.
 * El tono no lo pone ningún canal: lo reproduce [CallRinger].
 */
internal class CallNotifier(context: Context) {
    private val app = context.applicationContext
    private val manager = NotificationManagerCompat.from(app)
    private val lookup = PhoneLookup.get(app)
    private val quiet = HashMap<String, Boolean>()

    init {
        val system = app.getSystemService(NotificationManager::class.java)
        system?.createNotificationChannel(
            NotificationChannel(CHANNEL_INCOMING, app.getString(R.string.c_channel_incoming), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // el tono lo reproduce Nexora
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        system?.createNotificationChannel(
            NotificationChannel(CHANNEL_INCOMING_QUIET, app.getString(R.string.c_channel_incoming_quiet), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        system?.createNotificationChannel(
            NotificationChannel(CHANNEL_ONGOING, app.getString(R.string.c_channel_ongoing), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
            },
        )
    }

    /** [quiet] = true cuando Nexora ya muestra la llamada con su propia ventana. */
    fun setIncomingQuiet(callId: String, quiet: Boolean) {
        this.quiet[callId] = quiet
    }

    fun update(calls: List<CallInfo>) {
        quiet.keys.retainAll(calls.map { it.id }.toSet())
        val main = CallManager.primary(calls)
        if (main == null || main.phase == CallPhase.Ended) {
            cancelAll(); return
        }
        val match = runCatching { lookup.findBlocking(main.number) }.getOrNull()
        val number = main.number.takeIf(String::isNotBlank)?.let { PhoneNumbers.display(it) }
        val name = match?.name ?: number ?: app.getString(R.string.c_unknown)
        if (main.phase == CallPhase.Incoming) {
            manager.cancel(ID_ONGOING)
            val isQuiet = quiet[main.id] == true
            // Al cambiar de canal hay que retirar la otra variante.
            manager.cancel(if (isQuiet) ID_INCOMING else ID_INCOMING_QUIET)
            if (isQuiet) post(ID_INCOMING_QUIET, incomingQuiet(main, name))
            else post(ID_INCOMING, incomingAlert(main, name, number.takeIf { match != null }, match?.photoThumbUri))
        } else {
            manager.cancel(ID_INCOMING)
            manager.cancel(ID_INCOMING_QUIET)
            post(ID_ONGOING, ongoing(main, name))
        }
    }

    fun cancelAll() {
        manager.cancel(ID_INCOMING)
        manager.cancel(ID_INCOMING_QUIET)
        manager.cancel(ID_ONGOING)
    }

    private fun screen(answerId: String? = null): PendingIntent = PendingIntent.getActivity(
        app, if (answerId != null) 10 else 0,
        Intent().setClassName(app, CallManager.IN_CALL_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { answerId?.let { putExtra(CallManager.EXTRA_ANSWER, it) } },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(action: String, id: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        app, code,
        Intent(app, CallActionReceiver::class.java).setAction(action).putExtra(CallActionReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun photo(uri: String?) = uri?.let {
        runCatching { app.contentResolver.openInputStream(Uri.parse(it))?.use(BitmapFactory::decodeStream) }.getOrNull()
    }

    /** Aviso emergente del sistema con el estilo de llamada (Contestar abre la pantalla). */
    private fun incomingAlert(call: CallInfo, name: String, number: String?, photoUri: String?): android.app.Notification {
        val bitmap = photo(photoUri)
        val person = Person.Builder().setName(name).setImportant(true)
            .apply { bitmap?.let { setIcon(IconCompat.createWithBitmap(it)) } }
            .build()
        return NotificationCompat.Builder(app, CHANNEL_INCOMING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(name)
            .setContentText(number ?: app.getString(R.string.c_incoming))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(screen())
            .setFullScreenIntent(screen(), true)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    person,
                    action(CallActionReceiver.ACTION_DECLINE, call.id, 1),
                    screen(answerId = call.id),
                ),
            )
            .build()
    }

    /** Entrante cuando ya se ve la ventana de Nexora: sin aviso emergente, con acciones. */
    private fun incomingQuiet(call: CallInfo, name: String) = NotificationCompat.Builder(app, CHANNEL_INCOMING_QUIET)
        .setSmallIcon(R.drawable.ic_stat_call)
        .setContentTitle(name)
        .setContentText(app.getString(R.string.c_incoming))
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(screen())
        .addAction(0, app.getString(R.string.c_decline), action(CallActionReceiver.ACTION_DECLINE, call.id, 1))
        .addAction(0, app.getString(R.string.c_answer), action(CallActionReceiver.ACTION_ANSWER_HERE, call.id, 2))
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
        } catch (_: IllegalArgumentException) {
            // Estilo de llamada rechazado por el sistema: se repite como aviso normal.
            runCatching { manager.notify(id, NotificationCompat.Builder(app, notification.channelId).setSmallIcon(R.drawable.ic_stat_call).setContentTitle(notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)).setContentIntent(screen()).setFullScreenIntent(screen(), true).build()) }
        }
    }

    companion object {
        const val CHANNEL_INCOMING = "llamadas_entrantes"
        const val CHANNEL_INCOMING_QUIET = "llamadas_entrantes_discretas"
        const val CHANNEL_ONGOING = "llamada_en_curso"
        private const val ID_INCOMING = 7101
        private const val ID_ONGOING = 7102
        private const val ID_INCOMING_QUIET = 7103
    }
}
