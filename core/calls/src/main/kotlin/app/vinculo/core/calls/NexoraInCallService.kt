package app.vinculo.core.calls

import android.app.KeyguardManager
import android.content.Intent
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.IncomingCallStyle
import app.vinculo.core.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Servicio que Android enlaza mientras hay llamadas, cuando Nexora es la app de teléfono
 * predeterminada. Reenvía cada llamada a [CallManager], hace sonar el tono elegido
 * ([CallRinger], IN_CALL_SERVICE_RINGING = true) y presenta la llamada entrante según el
 * estilo de los ajustes (ADR-0015):
 *  - teléfono bloqueado o pantalla apagada → siempre pantalla completa;
 *  - «Pantalla completa» → se abre la pantalla de llamada;
 *  - «Ventana emergente» o «Mini ventana» → tarjeta o cápsula flotante (si Android permite
 *    mostrar sobre otras apps; si no, el aviso emergente de notificación del sistema).
 */
class NexoraInCallService : InCallService() {

    private lateinit var notifier: CallNotifier
    private lateinit var ringer: CallRinger
    private lateinit var settingsRepository: SettingsRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var settings: AppSettings? = null
    private val presented = HashSet<String>()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        notifier = CallNotifier(this)
        ringer = CallRinger(this)
        settingsRepository = SettingsRepository(this)
        scope.launch { settingsRepository.settings.collect { settings = it } }
        // Al salir de la pantalla de llamada (Inicio, minimizar, otra app) con una llamada en
        // curso, la llamada sigue visible en la cápsula flotante.
        scope.launch {
            CallUi.fullScreenVisible.collect { visible ->
                if (!visible) {
                    handler.postDelayed(::showOngoingCapsule, 400)
                } else {
                    // Ya se ve la pantalla de Nexora: fuera el aviso emergente del sistema (no doble).
                    CallManager.calls.value.filter { it.phase == CallPhase.Incoming }.forEach { notifier.setIncomingQuiet(it.id, quiet = true) }
                    notifier.update(CallManager.calls.value)
                }
            }
        }
        scope.launch {
            CallUi.overlayVisible.collect { visible ->
                if (visible) {
                    CallManager.calls.value.filter { it.phase == CallPhase.Incoming }.forEach { notifier.setIncomingQuiet(it.id, quiet = true) }
                    notifier.update(CallManager.calls.value)
                }
            }
        }
        CallManager.service = this
        CallManager.onChanged = ::onCallsChanged
    }

    /** Ajustes al momento (DataStore los tiene en memoria); la copia en caché solo si tarda. */
    private fun currentSettings(): AppSettings =
        runBlocking { withTimeoutOrNull(400) { settingsRepository.settings.first() } } ?: settings ?: AppSettings()

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        if (CallManager.calls.value.isEmpty()) CallUi.resetTrace() // registro nuevo para cada llamada
        val id = CallManager.added(call)
        val info = CallManager.calls.value.firstOrNull { it.id == id }
        if (info?.phase == CallPhase.Incoming) presentIncoming(id) else openCallScreen()
    }

    private fun onCallsChanged() {
        val calls = CallManager.calls.value
        presented.retainAll(calls.map { it.id }.toSet())
        // Una llamada que pasó a sonar después de añadirse (raro, pero posible).
        calls.firstOrNull { it.phase == CallPhase.Incoming && it.id !in presented }?.let { presentIncoming(it.id) }
        // Deja de sonar en cuanto se contesta, rechaza o cuelga; al terminar todas las llamadas,
        // el volumen y el modo de sonido vuelven a como estaban.
        if (ringer.isRinging && calls.none { it.phase == CallPhase.Incoming }) ringer.stop()
        // Llamada contestada desde la notificación o la ventana sin pantalla completa: cápsula.
        if (calls.any { it.phase == CallPhase.Active } && !CallUi.fullScreenVisible.value && !CallUi.overlayVisible.value) {
            handler.postDelayed(::showOngoingCapsule, 800)
        }
        if (calls.none { it.phase != CallPhase.Ended }) {
            ringer.restore()
            CallDiagnostics.save(this)
        }
        notifier.update(calls)
    }

    private fun presentIncoming(id: String) {
        if (!presented.add(id)) return
        val calls = CallManager.calls.value
        val info = calls.firstOrNull { it.id == id } ?: return
        val s = currentSettings()
        val otherActive = calls.any { it.id != id && it.phase in setOf(CallPhase.Active, CallPhase.Holding, CallPhase.Dialing, CallPhase.Connecting) }
        ringer.start(id, CallManager.rawCall(id), info.number, s, otherActive)

        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true ||
            getSystemService(PowerManager::class.java)?.isInteractive == false
        val overlay = CallUi.overlay
        val canOverlay = CallUi.canDrawOverlays(this)
        CallUi.lastPresentation = "estilo=${s.incomingCallStyle} bloqueado=$locked otra=$otherActive " +
            "pantallaVisible=${CallUi.fullScreenVisible.value} ventana=${overlay != null} permiso=$canOverlay"
        CallUi.trace("entrante: " + CallUi.lastPresentation)
        when {
            // Bloqueado: se abre la pantalla de Nexora (enciende la pantalla) y la notificación queda
            // discreta para no salir doble. Si la pantalla no llega a abrirse, la vigilancia pasa
            // al aviso de pantalla completa del sistema.
            locked -> {
                notifier.setIncomingQuiet(id, quiet = true)
                openCallScreen()
            }
            s.incomingCallStyle == IncomingCallStyle.FullScreen || otherActive || CallUi.fullScreenVisible.value -> {
                notifier.setIncomingQuiet(id, quiet = true)
                openCallScreen()
            }
            overlay != null && canOverlay -> {
                notifier.setIncomingQuiet(id, quiet = true)
                overlay.show(id, s.incomingCallStyle)
            }
            // Sin permiso para mostrar sobre otras apps: aviso emergente del sistema.
            else -> notifier.setIncomingQuiet(id, quiet = false)
        }
        notifier.update(CallManager.calls.value)
        ensureVisible(id, attempt = 1)
    }

    /**
     * Vigilancia: si pasado un momento la llamada sigue sonando y no se ve ni la pantalla
     * completa ni la ventana flotante (el sistema o el fabricante bloqueó la apertura, el
     * permiso se retiró…), se reintenta y además se pasa al aviso emergente del sistema con
     * pantalla completa, para que nunca quede solo una notificación silenciosa.
     */
    private fun ensureVisible(id: String, attempt: Int) {
        handler.postDelayed({
            val info = CallManager.calls.value.firstOrNull { it.id == id }
            if (info?.phase != CallPhase.Incoming) return@postDelayed
            if (CallUi.fullScreenVisible.value || CallUi.overlayVisible.value) return@postDelayed
            CallUi.trace("vigilancia: no se ve la llamada (intento $attempt), se reintenta")
            notifier.setIncomingQuiet(id, quiet = false)
            notifier.update(CallManager.calls.value)
            val s = settings ?: AppSettings()
            val overlay = CallUi.overlay
            if (s.incomingCallStyle != IncomingCallStyle.FullScreen && overlay != null && CallUi.canDrawOverlays(this)) {
                overlay.show(id, s.incomingCallStyle)
            } else {
                openCallScreen()
            }
            if (attempt < 3) ensureVisible(id, attempt + 1)
        }, if (attempt == 1) 1_500L else 2_500L)
    }

    private fun showOngoingCapsule() {
        val call = CallManager.primary(CallManager.calls.value) ?: return
        if (call.phase == CallPhase.Incoming || call.phase == CallPhase.Ended || call.phase == CallPhase.Disconnecting) return
        if (CallUi.fullScreenVisible.value || CallUi.overlayVisible.value) return
        if (settings?.ongoingCapsule == false || !CallUi.canDrawOverlays(this)) return
        CallUi.trace("cápsula de llamada en curso")
        CallUi.overlay?.show(call.id, IncomingCallStyle.Mini)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.removed(call)
    }

    /** El usuario pulsó un botón de volumen mientras sonaba: silencio sin rechazar. */
    override fun onSilenceRinger() {
        super.onSilenceRinger()
        ringer.stop()
    }

    @Deprecated("Sustituido por CallEndpoint en Android 14, pero sigue funcionando en todas las versiones.")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        CallManager.audioChanged(audioState)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        ringer.restore()
        CallDiagnostics.save(this)
        scope.cancel()
        // Si Android ya enlazó otro servicio para una llamada nueva, no se toca su estado.
        if (CallManager.service === this) {
            notifier.cancelAll()
            CallUi.overlay?.hide()
            CallManager.clear()
            CallManager.onChanged = null
            CallManager.service = null
        }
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
