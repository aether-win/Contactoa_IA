package app.vinculo.core.calls

import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.VideoProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Estado de una llamada, en términos que la interfaz entiende. */
enum class CallPhase { Incoming, Dialing, Connecting, Active, Holding, Disconnecting, Ended, SelectSim }

/** Instantánea de una llamada para pintar la pantalla y las notificaciones. */
data class CallInfo(
    val id: String,
    val number: String,
    val phase: CallPhase,
    /** Momento (reloj de pared) en que se conectó; 0 si aún no. Para el cronómetro. */
    val connectedAt: Long,
    val isConference: Boolean,
    val canHold: Boolean,
    val canMerge: Boolean,
    val canSwap: Boolean,
    /** SIM entre las que elegir cuando [phase] es [CallPhase.SelectSim]. */
    val simChoices: List<PhoneAccountHandle>,
    /** Motivo legible al terminar (ocupado, rechazada…), si el sistema lo da. */
    val endReason: String?,
    /** El operador o el teléfono rechazaron poner esta llamada en espera. */
    val holdRefused: Boolean = false,
)

/** Estado del audio de la llamada: silencio y salida (auricular, altavoz, Bluetooth, cable). */
data class AudioInfo(
    val muted: Boolean = false,
    val route: Int = CallAudioState.ROUTE_EARPIECE,
    val supportedRoutes: Int = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER,
) {
    fun supports(route: Int) = supportedRoutes and route == route
}

/**
 * Llamadas en curso. Lo alimenta [NexoraInCallService] (lo enlaza Android cuando Nexora es
 * la app de teléfono predeterminada) y lo leen la pantalla de llamada y las notificaciones.
 * Todas las órdenes (contestar, colgar, espera…) van a la API pública de Telecom.
 */
object CallManager {
    private val _calls = MutableStateFlow<List<CallInfo>>(emptyList())
    val calls: StateFlow<List<CallInfo>> = _calls.asStateFlow()

    private val _audio = MutableStateFlow(AudioInfo())
    val audio: StateFlow<AudioInfo> = _audio.asStateFlow()

    /** Clase de la actividad de llamada (vive en :feature:incall; :core no la conoce). */
    const val IN_CALL_ACTIVITY = "app.vinculo.feature.incall.InCallActivity"

    /** Extra de la pantalla de llamada: id de la llamada que hay que contestar al abrirla. */
    const val EXTRA_ANSWER = "contestar"

    internal var service: InCallService? = null
    private val live = LinkedHashMap<String, Call>()
    private val ids = HashMap<Call, String>()
    /**
     * Momento en que Nexora vio cada llamada pasar a activa. Algunos teléfonos (p. ej. Samsung)
     * dejan connectTimeMillis en 0: entonces el cronómetro cuenta desde aquí.
     */
    private val activeSince = HashMap<String, Long>()
    private var counter = 0
    internal var onChanged: (() -> Unit)? = null

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = publish()
        override fun onDetailsChanged(call: Call, details: Call.Details) = publish()
        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>) = publish()
        override fun onChildrenChanged(call: Call, children: MutableList<Call>) = publish()

        /** Android avisa si no se pudo poner en espera (p. ej. el operador no lo permite). */
        override fun onConnectionEvent(call: Call, event: String, extras: android.os.Bundle?) {
            if (event == EVENT_HOLD_FAILED || event == EVENT_SWAP_FAILED) {
                ids[call]?.let(holdRefused::add)
                publish()
            }
        }
    }

    /** Connection.EVENT_CALL_HOLD_FAILED (API 28) y el de cambio de llamada de Samsung/AOSP. */
    private const val EVENT_HOLD_FAILED = "android.telecom.event.CALL_HOLD_FAILED"
    private const val EVENT_SWAP_FAILED = "android.telecom.event.CALL_SWITCH_FAILED"
    private val holdRefused = HashSet<String>()

    internal fun added(call: Call): String {
        val id = "c${++counter}"
        live[id] = call
        ids[call] = id
        call.registerCallback(callback)
        publish()
        return id
    }

    internal fun rawCall(id: String): Call? = live[id]

    internal fun removed(call: Call) {
        call.unregisterCallback(callback)
        ids.remove(call)?.let { live.remove(it); activeSince.remove(it); holdRefused.remove(it) }
        publish()
    }

    @Suppress("DEPRECATION")
    internal fun audioChanged(state: CallAudioState?) {
        state ?: return
        _audio.value = AudioInfo(state.isMuted, state.route, state.supportedRouteMask)
    }

    internal fun clear() {
        live.values.forEach { it.unregisterCallback(callback) }
        live.clear()
        activeSince.clear()
        holdRefused.clear()
        ids.clear()
        _calls.value = emptyList()
    }

    private fun publish() {
        _calls.value = live.map { (id, call) -> snapshot(id, call) }
            // Las llamadas que forman parte de una conferencia se muestran dentro de ella.
            .filterNot { info -> live[info.id]?.parent != null }
        onChanged?.invoke()
    }

    @Suppress("DEPRECATION")
    private fun stateOf(call: Call): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) call.details.state else call.state

    private fun snapshot(id: String, call: Call): CallInfo {
        val details = call.details
        val phase = when (stateOf(call)) {
            Call.STATE_RINGING -> CallPhase.Incoming
            Call.STATE_NEW, Call.STATE_CONNECTING, Call.STATE_PULLING_CALL -> CallPhase.Connecting
            Call.STATE_DIALING -> CallPhase.Dialing
            Call.STATE_ACTIVE -> CallPhase.Active
            Call.STATE_HOLDING -> CallPhase.Holding
            Call.STATE_DISCONNECTING -> CallPhase.Disconnecting
            Call.STATE_SELECT_PHONE_ACCOUNT -> CallPhase.SelectSim
            else -> CallPhase.Ended
        }
        return CallInfo(
            id = id,
            number = details.handle?.schemeSpecificPart.orEmpty(),
            phase = phase,
            connectedAt = connectedAt(id, phase, details.connectTimeMillis),
            isConference = details.hasProperty(Call.Details.PROPERTY_CONFERENCE),
            // Solo CAPABILITY_HOLD dice que ahora se puede; SUPPORT_HOLD es «en teoría».
            canHold = details.can(Call.Details.CAPABILITY_HOLD) && id !in holdRefused,
            holdRefused = id in holdRefused,
            canMerge = details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) || call.conferenceableCalls.isNotEmpty(),
            canSwap = details.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) || live.size > 1,
            simChoices = if (phase == CallPhase.SelectSim) simChoices(call) else emptyList(),
            endReason = details.disconnectCause?.label?.toString()?.takeIf(String::isNotBlank),
        )
    }

    /** Hora de conexión fiable para el cronómetro (la del sistema si es válida; si no, la propia). */
    private fun connectedAt(id: String, phase: CallPhase, reported: Long): Long {
        val now = System.currentTimeMillis()
        if (phase == CallPhase.Active || phase == CallPhase.Holding) activeSince.getOrPut(id) { now }
        val plausible = reported > 0 && reported <= now + 5_000 && now - reported < 24 * 60 * 60 * 1000L
        return if (plausible) reported else activeSince[id] ?: 0L
    }

    @Suppress("DEPRECATION")
    private fun simChoices(call: Call): List<PhoneAccountHandle> {
        val fromExtras = listOfNotNull(call.details.extras, call.details.intentExtras).firstNotNullOfOrNull { bundle ->
            runCatching { bundle.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS) }.getOrNull()
        }
        return fromExtras.orEmpty()
    }

    private fun call(id: String): Call? = live[id]

    // ------------------------------------------------------------------ órdenes

    fun answer(id: String) {
        call(id)?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    /** Rechaza; con [message] envía además ese SMS al que llama (lo gestiona Android). */
    fun reject(id: String, message: String? = null) {
        val c = call(id) ?: return
        if (message.isNullOrBlank()) c.reject(false, null) else c.reject(true, message)
    }

    fun hangUp(id: String) {
        val c = call(id) ?: return
        if (stateOf(c) == Call.STATE_RINGING) c.reject(false, null) else c.disconnect()
    }

    /** Cuelga todas (por ejemplo, desde la notificación). */
    fun hangUpAll() = live.keys.toList().forEach(::hangUp)

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    fun setHold(id: String, hold: Boolean) {
        val c = call(id) ?: return
        if (hold) {
            c.hold()
            // Algunos fabricantes no envían el evento de fallo: si a los 3 s sigue activa, el
            // operador no lo permitió y el botón queda bloqueado para esta llamada.
            main.postDelayed({
                if (live[id] === c && stateOf(c) == Call.STATE_ACTIVE) {
                    holdRefused.add(id)
                    publish()
                }
            }, 3_000)
        } else {
            c.unhold()
        }
    }

    /** Cambia entre dos llamadas: la activa pasa a espera y la otra se reanuda. */
    fun swap() {
        val calls = live.values.toList()
        val active = calls.firstOrNull { stateOf(it) == Call.STATE_ACTIVE }
        val held = calls.firstOrNull { stateOf(it) == Call.STATE_HOLDING }
        if (active?.details?.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) == true) {
            active.swapConference(); return
        }
        active?.hold()
        held?.unhold()
    }

    /** Une las llamadas en una conferencia (si el operador lo permite). */
    fun merge() {
        val calls = live.values.toList()
        val active = calls.firstOrNull { stateOf(it) == Call.STATE_ACTIVE } ?: return
        if (active.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) {
            active.mergeConference()
        } else {
            active.conferenceableCalls.firstOrNull()?.let(active::conference)
        }
    }

    fun selectSim(id: String, handle: PhoneAccountHandle) {
        call(id)?.phoneAccountSelected(handle, false)
    }

    fun dtmfDown(id: String, digit: Char) {
        call(id)?.playDtmfTone(digit)
    }

    fun dtmfUp(id: String) {
        call(id)?.stopDtmfTone()
    }

    fun setMuted(muted: Boolean) {
        service?.setMuted(muted)
    }

    @Suppress("DEPRECATION")
    fun setRoute(route: Int) {
        service?.setAudioRoute(route)
    }

    /** Alterna altavoz ↔ auricular (o Bluetooth/cable si es lo que había). */
    fun toggleSpeaker() {
        val audio = _audio.value
        if (audio.route == CallAudioState.ROUTE_SPEAKER) {
            setRoute(if (audio.supports(CallAudioState.ROUTE_WIRED_HEADSET)) CallAudioState.ROUTE_WIRED_HEADSET else CallAudioState.ROUTE_EARPIECE)
        } else {
            setRoute(CallAudioState.ROUTE_SPEAKER)
        }
    }

    /** Llamada principal para mostrar: entrante primero, luego activa, luego la más reciente. */
    fun primary(calls: List<CallInfo>): CallInfo? =
        calls.firstOrNull { it.phase == CallPhase.Incoming }
            ?: calls.firstOrNull { it.phase == CallPhase.SelectSim }
            ?: calls.firstOrNull { it.phase == CallPhase.Active }
            ?: calls.firstOrNull { it.phase == CallPhase.Dialing || it.phase == CallPhase.Connecting }
            ?: calls.lastOrNull()
}
