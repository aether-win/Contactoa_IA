package app.vinculo.core.messaging.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.receive.goAsyncIo

/**
 * Alarmas exactas para los mensajes programados (ADR-0013). Funcionan aunque el teléfono
 * esté en reposo (Doze). Android 12+ exige que el usuario lo permita («Alarmas y
 * recordatorios»); sin ese permiso no se pone alarma y el mensaje sale con WorkManager,
 * que puede retrasarse unos minutos.
 */
object ExactSchedule {
    const val ACTION_SEND = "app.vinculo.messaging.SEND_SCHEDULED"
    const val EXTRA_ID = "id"

    /** true si se pueden poner alarmas exactas (siempre en Android 8–11). */
    fun canUseExact(context: Context): Boolean {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
    }

    fun set(context: Context, id: Long, sendAt: Long) {
        if (!canUseExact(context)) return
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, sendAt, pendingIntent(context, id))
        } catch (_: SecurityException) {
            // Permiso retirado justo ahora: queda el respaldo de WorkManager.
        }
    }

    fun cancel(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context, id))
    }

    private fun pendingIntent(context: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        Intent(context, ScheduledAlarmReceiver::class.java).setAction(ACTION_SEND).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/**
 * Recibe la alarma exacta y envía el mensaje. También vuelve a poner las alarmas tras
 * reiniciar el teléfono o cuando el usuario concede el permiso de alarmas exactas.
 */
class ScheduledAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        goAsyncIo {
            val messaging = Messaging.get(app)
            val dao = messaging.database.scheduled()
            when (intent.action) {
                ExactSchedule.ACTION_SEND -> {
                    val id = intent.getLongExtra(ExactSchedule.EXTRA_ID, -1)
                    val item = dao.get(id) ?: return@goAsyncIo
                    // Se reclama antes de enviar: si el trabajador ya lo tomó, no se repite.
                    if (dao.delete(id) == 0) return@goAsyncIo
                    ScheduledSendWorker.cancel(app, id)
                    messaging.repository.send(item.threadId, item.body, item.subscriptionId)
                }
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
                -> dao.all().forEach { ExactSchedule.set(app, it.id, it.sendAt) }
            }
        }
    }
}
