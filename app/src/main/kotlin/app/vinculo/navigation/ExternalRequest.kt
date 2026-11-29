package app.vinculo.navigation

import android.content.Intent
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.receive.addressesFromUri

/** Peticiones que llegan desde fuera de la app (notificaciones, otras apps). */
sealed interface ExternalRequest {
    data class OpenThread(val threadId: Long) : ExternalRequest
    data class Compose(val address: String, val text: String?) : ExternalRequest
    data class Share(val text: String) : ExternalRequest

    companion object {
        private val smsSchemes = setOf("sms", "smsto", "mms", "mmsto")

        fun from(intent: Intent?): ExternalRequest? {
            intent ?: return null
            val threadId = intent.getLongExtra(Messaging.EXTRA_THREAD_ID, -1)
            if (threadId >= 0) return OpenThread(threadId)

            val data = intent.data
            if ((intent.action == Intent.ACTION_SENDTO || intent.action == Intent.ACTION_VIEW) &&
                (data?.scheme?.lowercase() ?: "") in smsSchemes
            ) {
                val address = data?.let(::addressesFromUri)?.firstOrNull() ?: return null
                val text = intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                return Compose(address, text)
            }
            if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
                return intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf(String::isNotBlank)?.let(::Share)
            }
            return null
        }
    }
}
