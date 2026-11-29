package app.vinculo.core.calls

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Botones de las notificaciones de llamada. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        when (intent.action) {
            ACTION_ANSWER -> {
                CallManager.answer(id)
                // Al contestar desde la notificación se abre la pantalla de llamada.
                runCatching {
                    context.startActivity(
                        Intent().setClassName(context, CallManager.IN_CALL_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
            ACTION_DECLINE -> CallManager.reject(id)
            ACTION_HANG_UP -> CallManager.hangUp(id)
            ACTION_SPEAKER -> CallManager.toggleSpeaker()
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val ACTION_ANSWER = "app.vinculo.calls.ANSWER"
        const val ACTION_DECLINE = "app.vinculo.calls.DECLINE"
        const val ACTION_HANG_UP = "app.vinculo.calls.HANG_UP"
        const val ACTION_SPEAKER = "app.vinculo.calls.SPEAKER"
    }
}
