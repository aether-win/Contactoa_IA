package app.vinculo.core.messaging.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.receive.goAsyncIo

/** Acciones de la notificación: responder sin abrir la app y marcar como leído. */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val threadId = intent.getLongExtra(Messaging.EXTRA_THREAD_ID, -1)
        if (threadId < 0) return
        val messaging = Messaging.get(context)
        when (intent.action) {
            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(MessageNotifier.KEY_REPLY)?.toString()?.trim()
                if (text.isNullOrEmpty()) return
                goAsyncIo {
                    // Mismo camino que el chat: SMS en 1 a 1, MMS en grupos.
                    messaging.repository.send(threadId, text, subscriptionId = -1)
                    messaging.store.markThreadRead(threadId)
                    messaging.notifier.cancel(threadId)
                }
            }
            ACTION_MARK_READ -> goAsyncIo {
                messaging.store.markThreadRead(threadId)
                messaging.notifier.cancel(threadId)
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "app.vinculo.messaging.REPLY"
        const val ACTION_MARK_READ = "app.vinculo.messaging.MARK_READ"
    }
}
