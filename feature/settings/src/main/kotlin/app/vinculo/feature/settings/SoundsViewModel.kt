package app.vinculo.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.IncomingCallStyle
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.data.ToneKind
import app.vinculo.core.data.ToneOption
import app.vinculo.core.data.Tones
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Avisos de la pantalla de tonos. */
sealed interface ToneMessage {
    data class Added(val title: String) : ToneMessage
    data object NotAudio : ToneMessage
    data object TooBig : ToneMessage
    data object NoSound : ToneMessage
    data object UnsupportedVideo : ToneMessage
    data object Failed : ToneMessage
}

/**
 * Ajustes de llamadas (estilo de llamada entrante, tono, vibración, proximidad, animaciones,
 * respuestas rápidas), tonos de llamada y de mensaje, y números propios por SIM.
 */
class SoundsViewModel(
    private val settings: SettingsRepository,
    private val tones: Tones,
) : ViewModel() {

    val appSettings: StateFlow<AppSettings> = settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _systemTones = MutableStateFlow<Map<ToneKind, List<ToneOption>>>(emptyMap())
    val systemTones: StateFlow<Map<ToneKind, List<ToneOption>>> = _systemTones.asStateFlow()

    private val _messages = MutableSharedFlow<ToneMessage>(extraBufferCapacity = 2)
    val messages: SharedFlow<ToneMessage> = _messages

    fun loadTones(kind: ToneKind) {
        if (_systemTones.value.containsKey(kind)) return
        viewModelScope.launch { _systemTones.value = _systemTones.value + (kind to tones.systemTones(kind)) }
    }

    fun toneTitle(kind: ToneKind, s: AppSettings): String? =
        tones.titleOf(if (kind == ToneKind.Call) s.callRingtone else s.messageTone, kind, s.customTones)

    fun uriToPlay(kind: ToneKind, stored: String): Uri? = tones.resolve(stored, kind)

    fun setStyle(style: IncomingCallStyle) = viewModelScope.launch { settings.setIncomingCallStyle(style) }
    fun setVibrate(on: Boolean) = viewModelScope.launch { settings.setVibrateOnRing(on) }
    fun setRingBoost(on: Boolean) = viewModelScope.launch { settings.setRingVolumeBoost(on) }
    fun setRingLevel(percent: Int) = viewModelScope.launch { settings.setRingVolumeLevel(percent) }
    fun setStrongVibration(on: Boolean) = viewModelScope.launch { settings.setStrongVibration(on) }
    fun setOngoingCapsule(on: Boolean) = viewModelScope.launch { settings.setOngoingCapsule(on) }
    fun setProximity(on: Boolean) = viewModelScope.launch { settings.setProximitySensor(on) }
    fun setAnimations(on: Boolean) = viewModelScope.launch { settings.setCallAnimations(on) }
    fun setQuickReplies(list: List<String>) = viewModelScope.launch { settings.setCallQuickReplies(list) }
    fun setSimNumber(slot: Int, number: String, origin: app.vinculo.core.model.NumberOrigin = app.vinculo.core.model.NumberOrigin.Manual) =
        viewModelScope.launch { settings.setSimNumber(slot, number, origin) }

    fun choose(kind: ToneKind, uri: String) = viewModelScope.launch {
        if (kind == ToneKind.Call) settings.setCallRingtone(uri) else settings.setMessageTone(uri)
    }

    /** Copia un audio elegido por el usuario y lo deja seleccionado para [kind]. */
    fun import(kind: ToneKind, source: Uri) = viewModelScope.launch {
        tones.import(source).fold(
            onSuccess = { tone ->
                settings.addCustomTone(tone)
                choose(kind, tone.uri)
                _messages.tryEmit(ToneMessage.Added(tone.title))
            },
            onFailure = { e ->
                _messages.tryEmit(
                    when (e.message) {
                        "no_audio" -> ToneMessage.NotAudio
                        "grande" -> ToneMessage.TooBig
                        "sin_sonido" -> ToneMessage.NoSound
                        "formato" -> ToneMessage.UnsupportedVideo
                        else -> ToneMessage.Failed
                    },
                )
            },
        )
    }

    fun removeCustom(uri: String) = viewModelScope.launch {
        settings.removeCustomTone(uri)
        tones.delete(uri)
    }

    suspend fun current(): AppSettings = settings.settings.first()
}
