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
            // Desde la notificación discreta: la llamada sigue en la ventana flotante de Nexora.
            ACTION_ANSWER_HERE -> CallManager.answer(id)
            ACTION_DECLINE -> CallManager.reject(id)
            ACTION_HANG_UP -> CallManager.hangUp(id)
            ACTION_SPEAKER -> CallManager.toggleSpeaker()
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val ACTION_ANSWER = "app.vinculo.calls.ANSWER"
        const val ACTION_ANSWER_HERE = "app.vinculo.calls.ANSWER_HERE"
        const val ACTION_DECLINE = "app.vinculo.calls.DECLINE"
        const val ACTION_HANG_UP = "app.vinculo.calls.HANG_UP"
        const val ACTION_SPEAKER = "app.vinculo.calls.SPEAKER"
    }
}
