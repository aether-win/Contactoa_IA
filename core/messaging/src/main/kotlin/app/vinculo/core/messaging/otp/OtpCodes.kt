package app.vinculo.core.messaging.otp

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.vinculo.core.messaging.R

/** ¿Tiene Nexora el «Acceso a notificaciones» (para códigos de otras apps)? */
object OtpListenerStatus {
    fun isEnabled(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun component(context: Context) = ComponentName(context, OtpNotificationListener::class.java)
}

/**
 * Códigos de verificación: copiarlos al portapapeles (marcados como sensibles, para que
 * Android no los muestre en la vista previa) y la notificación compacta «Copiar código»
 * para los códigos que llegan por otras apps.
 */
object OtpCodes {
    const val CHANNEL = "codigos"
    private const val EXTRA_CODE = "codigo"
    private const val EXTRA_NOTIFICATION = "notificacion"
    private const val EXTRA_SOURCE = "origen"
    private const val ID_BASE = 820_000

    /** Códigos mostrados hace poco (no se repiten si llegan por SMS y por otra app). */
    private val recent = LinkedHashMap<String, Long>()

    @Synchronized
    fun seenRecently(code: String): Boolean {
        val now = System.currentTimeMillis()
        recent.entries.removeAll { now - it.value > 3 * 60_000 }
        val seen = recent.containsKey(code)
        recent[code] = now
        return seen
    }

    /** Copia [code] al portapapeles. Devuelve true si se pudo. */
    fun copy(context: Context, code: String): Boolean {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
        val clip = ClipData.newPlainText(context.getString(R.string.otp_clip_label), code)
        // Android 13+: contenido sensible, no se muestra en la confirmación del sistema.
        clip.description.extras = PersistableBundle().apply {
            putBoolean(if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
        }
        return runCatching { clipboard.setPrimaryClip(clip) }.isSuccess
    }

    /** Acción de notificación que copia el código sin abrir la app. */
    fun copyIntent(context: Context, code: String, notificationId: Int, source: String? = null): PendingIntent {
        val intent = Intent(context, OtpCopyReceiver::class.java)
            .putExtra(EXTRA_CODE, code)
            .putExtra(EXTRA_NOTIFICATION, notificationId)
            .putExtra(EXTRA_SOURCE, source)
        return PendingIntent.getBroadcast(
            context, (code + notificationId).hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel(context: Context) {
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        if (system.getNotificationChannel(CHANNEL) != null) return
        system.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.otp_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.otp_channel_description)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            },
        )
    }

    private fun idFor(source: String) = ID_BASE + (source.hashCode() and 0xFFFF)

    /** Notificación compacta con el código de [appName] y el botón «Copiar código». */
    @SuppressLint("MissingPermission")
    fun notifyFromApp(context: Context, source: String, appName: String, code: String, text: String, appIcon: Bitmap?) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)
        val id = idFor(source)
        val publicVersion = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(context.getString(R.string.otp_public))
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setLargeIcon(appIcon)
            .setSubText(appName)
            .setContentTitle(context.getString(R.string.otp_title, code))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setTimeoutAfter(10 * 60_000L) // los códigos caducan: se retira sola
            .addAction(R.drawable.ic_stat_message, context.getString(R.string.otp_copy), copyIntent(context, code, id, appName))
            .build()
        runCatching { manager.notify(id, notification) }
    }

    /** Tras copiar: la notificación de otra app se convierte en «Código copiado» y se va sola. */
    @SuppressLint("MissingPermission")
    internal fun confirmCopied(context: Context, notificationId: Int, code: String, source: String?) {
        if (notificationId < ID_BASE) return // las de SMS las gestiona MessageNotifier
        val manager = NotificationManagerCompat.from(context)
        val done = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setSubText(source)
            .setContentTitle(context.getString(R.string.otp_copied_title, code))
            .setContentText(context.getString(R.string.otp_copied_text))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(6_000)
            .build()
        runCatching { manager.notify(notificationId, done) }
    }

    internal fun handle(context: Context, intent: Intent) {
        val code = intent.getStringExtra(EXTRA_CODE) ?: return
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION, -1)
        val copied = copy(context, code)
        // Android 13+ ya muestra su propia confirmación al copiar.
        if (copied && Build.VERSION.SDK_INT < 33) {
            Toast.makeText(context, context.getString(R.string.otp_copied_title, code), Toast.LENGTH_SHORT).show()
        }
        if (copied) confirmCopied(context, notificationId, code, intent.getStringExtra(EXTRA_SOURCE))
    }
}

/** Botón «Copiar código» de las notificaciones. */
class OtpCopyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = OtpCodes.handle(context, intent)
}
