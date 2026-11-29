package app.vinculo.core.calls

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.vinculo.core.data.PhoneLookup
import app.vinculo.core.model.PhoneNumbers

/**
 * Llamadas perdidas. Cuando Nexora es la app de teléfono, Android (Telecom) le pide mostrar el
 * aviso de llamadas perdidas (ACTION_SHOW_MISSED_CALLS_NOTIFICATION) en lugar de hacerlo la
 * app de teléfono del sistema. Nexora lo muestra con «Devolver llamada» y «Mensaje».
 */
class MissedCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION -> {
                val count = intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, 0)
                val number = intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER)
                val pending = goAsync()
                Thread {
                    try {
                        if (count <= 0) MissedCalls.cancel(context) else MissedCalls.show(context, count, number)
                    } finally {
                        pending.finish()
                    }
                }.start()
            }
            ACTION_CALL_BACK -> intent.getStringExtra(EXTRA_NUMBER)?.let { number ->
                MissedCalls.cancel(context)
                DialerRole.clearMissedCalls(context)
                DialerRole.placeCall(context, number)
            }
        }
    }

    companion object {
        const val ACTION_CALL_BACK = "app.vinculo.calls.CALL_BACK"
        const val EXTRA_NUMBER = "numero"
    }
}

object MissedCalls {
    private const val CHANNEL = "llamadas_perdidas"
    private const val ID = 7201

    @SuppressLint("MissingPermission")
    fun show(context: Context, count: Int, number: String?) {
        val app = context.applicationContext
        val manager = NotificationManagerCompat.from(app)
        if (!manager.areNotificationsEnabled()) return
        app.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, app.getString(R.string.c_channel_missed), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val name = number?.takeIf(String::isNotBlank)?.let { runCatching { PhoneLookup.get(app).findBlocking(it)?.name }.getOrNull() ?: PhoneNumbers.display(it) }
            ?: app.getString(R.string.c_unknown)
        val open = app.packageManager.getLaunchIntentForPackage(app.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            ?.putExtra(EXTRA_OPEN_PHONE, true)
        val builder = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(if (count > 1) app.getString(R.string.c_missed_many, count) else app.getString(R.string.c_missed))
            .setContentText(name)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setAutoCancel(true)
            .setNumber(count)
            .apply {
                open?.let { setContentIntent(PendingIntent.getActivity(app, ID, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)) }
                if (count == 1 && !number.isNullOrBlank()) {
                    val back = Intent(app, MissedCallReceiver::class.java).setAction(MissedCallReceiver.ACTION_CALL_BACK)
                        .putExtra(MissedCallReceiver.EXTRA_NUMBER, number)
                    addAction(0, app.getString(R.string.c_call_back), PendingIntent.getBroadcast(app, ID + 1, back, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                    val sms = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).setPackage(app.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addAction(0, app.getString(R.string.c_message), PendingIntent.getActivity(app, ID + 2, sms, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                }
            }
        runCatching { manager.notify(ID, builder.build()) }
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }

    /** Extra con el que el aviso abre Nexora en la pestaña Teléfono. */
    const val EXTRA_OPEN_PHONE = "abrir_telefono"
}
