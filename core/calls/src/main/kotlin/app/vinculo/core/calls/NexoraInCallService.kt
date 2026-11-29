package app.vinculo.core.calls

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

/**
 * Servicio que Android enlaza mientras hay llamadas, cuando Nexora es la app de teléfono
 * predeterminada. Reenvía cada llamada a [CallManager], muestra las notificaciones y abre
 * la pantalla de llamada. El tono lo pone el sistema (IN_CALL_SERVICE_RINGING = false).
 */
class NexoraInCallService : InCallService() {

    private lateinit var notifier: CallNotifier

    override fun onCreate() {
        super.onCreate()
        notifier = CallNotifier(this)
        CallManager.service = this
        CallManager.onChanged = { notifier.update(CallManager.calls.value) }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.added(call)
        // Salientes: se abre la pantalla de llamada al instante. Entrantes: la notificación
        // a pantalla completa la abre si el teléfono está bloqueado; si no, se ve el aviso.
        if (CallManager.calls.value.none { it.phase == CallPhase.Incoming }) openCallScreen()
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.removed(call)
    }

    @Deprecated("Sustituido por CallEndpoint en Android 14, pero sigue funcionando en todas las versiones.")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        CallManager.audioChanged(audioState)
    }

    override fun onDestroy() {
        notifier.cancelAll()
        CallManager.clear()
        CallManager.onChanged = null
        CallManager.service = null
        super.onDestroy()
    }

    private fun openCallScreen() {
        runCatching {
            startActivity(
                Intent().setClassName(this, CallManager.IN_CALL_ACTIVITY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
    }
}
