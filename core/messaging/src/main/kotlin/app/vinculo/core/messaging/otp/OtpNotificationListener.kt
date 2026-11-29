package app.vinculo.core.messaging.otp

import android.app.Notification
import android.graphics.Bitmap
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.model.OtpDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Códigos de verificación que llegan por otras apps (WhatsApp, bancos, correo…). Solo
 * funciona si el usuario concede a Nexora el «Acceso a notificaciones» en Ajustes de
 * Android, y se puede desactivar en los ajustes de mensajes. Todo se analiza en el
 * teléfono: nada se guarda ni se envía (Nexora no tiene permiso de Internet).
 *
 * Límites de Android: en versiones recientes el sistema puede ocultar el texto de los
 * códigos a las apps con acceso a notificaciones; entonces no hay nada que detectar.
 */
class OtpNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.category == Notification.CATEGORY_CALL || n.category == Notification.CATEGORY_TRANSPORT) return
        val text = textOf(n).takeIf { it.isNotBlank() } ?: return
        scope.launch {
            if (!SettingsRepository(this@OtpNotificationListener).settings.first().otpOtherApps) return@launch
            val match = OtpDetector.detect(text) ?: return@launch
            if (OtpCodes.seenRecently(match.code)) return@launch
            val label = appLabel(sbn.packageName)
            OtpCodes.notifyFromApp(this@OtpNotificationListener, sbn.packageName, label, match.code, text.take(200), appIcon(sbn.packageName))
        }
    }

    /** Título, texto y último mensaje de la notificación. */
    private fun textOf(n: Notification): String {
        val extras = n.extras ?: return ""
        val parts = ArrayList<String>()
        extras.getCharSequence(Notification.EXTRA_TITLE)?.let { parts += it.toString() }
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        (big ?: text)?.let { parts += it }
        @Suppress("DEPRECATION")
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        messages?.lastOrNull()?.let { last ->
            (last as? android.os.Bundle)?.getCharSequence("text")?.let { parts += it.toString() }
        }
        return parts.distinct().joinToString("\n")
    }

    private fun appLabel(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() })

    private fun appIcon(pkg: String): Bitmap? = runCatching {
        val size = (48 * resources.displayMetrics.density).toInt()
        packageManager.getApplicationIcon(pkg).toBitmap(size, size)
    }.getOrNull()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
