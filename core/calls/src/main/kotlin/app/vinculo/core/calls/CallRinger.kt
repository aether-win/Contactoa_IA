package app.vinculo.core.calls

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.ContactsContract
import android.telecom.Call
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.ToneKind
import app.vinculo.core.data.Tones

/**
 * Tono y vibración de las llamadas entrantes (ADR-0015). Nexora suena con el tono elegido
 * en sus ajustes (o el de Android, o el propio del contacto) y respeta siempre:
 *  - el modo de sonido de Android (silencio → nada; vibración → solo vibra);
 *  - «No molestar» y la petición de silencio que hace Telecom al filtrar la llamada;
 *  - el botón de volumen, que la silencia (InCallService.onSilenceRinger).
 * Con otra llamada en curso no suena el tono: se oye el aviso de llamada en espera.
 *
 * «Subir el volumen si está bajo»: solo para llamadas y solo con el modo de sonido normal
 * (nunca saca al teléfono del modo silencio o vibración). Sube el volumen del tono al mínimo
 * elegido mientras suena y lo devuelve a como estaba al contestar, rechazar o silenciar.
 */
internal class CallRinger(context: Context) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val tones = Tones(app)
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var waitingTone: ToneGenerator? = null
    private var ringingId: String? = null
    /** Volumen del tono antes de subirlo (para devolverlo al terminar); null si no se tocó. */
    private var savedRingVolume: Int? = null
    /** Modo de sonido antes de pasarlo a «sonido» (vibración/silencio); null si no se tocó. */
    private var savedRingerMode: Int? = null

    val isRinging: Boolean get() = ringingId != null

    fun start(callId: String, call: Call?, number: String, settings: AppSettings, otherCallActive: Boolean) {
        if (ringingId == callId) return
        stop()
        ringingId = callId
        val am = audio
        val silent = silentRequested(call)
        val dnd = !allowedByDnd(number)
        CallUi.trace(
            "tono: modo=${modeName(am?.ringerMode)} volumen=${am?.getStreamVolume(AudioManager.STREAM_RING)}/" +
                "${am?.getStreamMaxVolume(AudioManager.STREAM_RING)} subir=${settings.ringVolumeBoost} " +
                "silencioPedido=$silent noMolestar=$dnd",
        )
        if (silent || dnd) return
        if (otherCallActive) {
            playCallWaiting()
            return
        }
        // «Subir el volumen si está bajo»: también saca al teléfono de vibración o silencio solo
        // durante esta llamada; al terminar, todo vuelve a como estaba (restore()).
        if (settings.ringVolumeBoost) boost(settings.ringVolumeLevel)
        val mode = am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (mode == AudioManager.RINGER_MODE_NORMAL) {
            playTone(contactRingtone(number) ?: tones.resolve(settings.callRingtone, ToneKind.Call))
        }
        if (mode != AudioManager.RINGER_MODE_SILENT && (settings.vibrateOnRing || mode == AudioManager.RINGER_MODE_VIBRATE)) {
            vibrate(settings.strongVibration)
        }
        CallUi.trace(
            "tono: suena=${player != null} vibra=${vibrator != null} modo=${modeName(am?.ringerMode)} " +
                "volumen=${am?.getStreamVolume(AudioManager.STREAM_RING)}",
        )
    }

    /** Deja de sonar y vibrar (contestada, rechazada o botón de volumen). El volumen sigue subido hasta [restore]. */
    fun stop() {
        ringingId = null
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        vibrator?.cancel()
        vibrator = null
        waitingTone?.release()
        waitingTone = null
    }

    private fun modeName(mode: Int?) = when (mode) {
        AudioManager.RINGER_MODE_NORMAL -> "sonido"
        AudioManager.RINGER_MODE_VIBRATE -> "vibración"
        AudioManager.RINGER_MODE_SILENT -> "silencio"
        else -> "?"
    }

    private fun boost(percent: Int) {
        val am = audio ?: return
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            val before = am.ringerMode
            // De vibración a sonido no hace falta permiso; desde silencio Android puede pedir el
            // acceso a «No molestar» (se ofrece en Ajustes de llamadas).
            runCatching { am.ringerMode = AudioManager.RINGER_MODE_NORMAL }
                .onSuccess { if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL && savedRingerMode == null) savedRingerMode = before }
                .onFailure { CallUi.trace("tono: no se pudo cambiar el modo (${it.javaClass.simpleName})") }
        }
        val max = am.getStreamMaxVolume(AudioManager.STREAM_RING)
        val current = am.getStreamVolume(AudioManager.STREAM_RING)
        val target = ((max * percent + 99) / 100).coerceIn(1, max)
        if (current >= target) return
        runCatching { am.setStreamVolume(AudioManager.STREAM_RING, target, 0) }
            .onSuccess { if (savedRingVolume == null) savedRingVolume = current }
            .onFailure { CallUi.trace("tono: no se pudo subir el volumen (${it.javaClass.simpleName})") }
    }

    /** Al terminar la llamada: volumen y modo de sonido como estaban antes. */
    fun restore() {
        stop()
        val am = audio ?: return
        val changed = savedRingVolume != null || savedRingerMode != null
        savedRingVolume?.let { previous -> runCatching { am.setStreamVolume(AudioManager.STREAM_RING, previous, 0) } }
        savedRingerMode?.let { previous -> runCatching { am.ringerMode = previous } }
        savedRingVolume = null
        savedRingerMode = null
        if (changed) {
            CallUi.trace("tono: restaurado modo=${modeName(am.ringerMode)} volumen=${am.getStreamVolume(AudioManager.STREAM_RING)}")
        }
    }

    @Suppress("DEPRECATION")
    private fun silentRequested(call: Call?): Boolean {
        val extras = call?.details?.extras ?: return false
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && extras.getBoolean(Call.EXTRA_SILENT_RINGING_REQUESTED, false)
    }

    /** «No molestar»: en Android 13+ se pregunta al sistema si este número puede sonar. */
    private fun allowedByDnd(number: String): Boolean {
        val nm = app.getSystemService(NotificationManager::class.java) ?: return true
        val filter = nm.currentInterruptionFilter
        if (filter == NotificationManager.INTERRUPTION_FILTER_ALL || filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return true
        if (filter == NotificationManager.INTERRUPTION_FILTER_NONE || filter == NotificationManager.INTERRUPTION_FILTER_ALARMS) return false
        return if (Build.VERSION.SDK_INT >= 33 && number.isNotBlank()) {
            runCatching { nm.matchesCallFilter(Uri.fromParts("tel", number, null)) }.getOrDefault(true)
        } else {
            true // antes de Android 13 lo decide Telecom con EXTRA_SILENT_RINGING_REQUESTED
        }
    }

    /** Tono propio del contacto (Contactos → tono personalizado), si lo tiene. */
    private fun contactRingtone(number: String): Uri? {
        if (number.isBlank()) return null
        return runCatching {
            val lookup = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            app.contentResolver.query(lookup, arrayOf(ContactsContract.PhoneLookup.CUSTOM_RINGTONE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf(String::isNotBlank)?.let(Uri::parse) else null
            }
        }.getOrNull()
    }

    private fun playTone(uri: Uri?) {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val candidates = listOfNotNull(uri, tones.systemDefault(ToneKind.Call), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
        for (candidate in candidates.distinct()) {
            val started = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(attributes)
                    setDataSource(app, candidate)
                    isLooping = true
                    prepare()
                    start()
                }
            }.getOrNull()
            if (started != null) {
                player = started
                return
            }
        }
    }

    private fun vibrate(strong: Boolean) {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            app.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            app.getSystemService(Vibrator::class.java)
        } ?: return
        if (!v.hasVibrator()) return
        val pattern = longArrayOf(0, 800, 600, 800, 1400)
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
        // Intensa: amplitud máxima y pulsos más largos (si el motor permite controlar la fuerza).
        val effect = if (strong && v.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(longArrayOf(0, 1100, 400, 1100, 900), intArrayOf(0, 255, 0, 255, 0), 1)
        } else if (strong) {
            VibrationEffect.createWaveform(longArrayOf(0, 1100, 400, 1100, 900), 1)
        } else {
            VibrationEffect.createWaveform(pattern, 1)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_RINGTONE))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, attributes)
        }
        vibrator = v
    }

    private fun playCallWaiting() {
        waitingTone = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80) }.getOrNull()
        waitingTone?.startTone(ToneGenerator.TONE_SUP_CALL_WAITING, 3_000)
    }
}
