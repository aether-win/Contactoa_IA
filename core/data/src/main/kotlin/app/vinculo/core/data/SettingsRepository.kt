package app.vinculo.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { System, Light, Dark }

/** Cómo se presenta una llamada entrante mientras se usa el teléfono (ADR-0015). */
enum class IncomingCallStyle {
    /** La pantalla de llamada de Nexora ocupa toda la pantalla. */
    FullScreen,
    /** Tarjeta flotante en la parte superior; se puede seguir usando la app abierta. */
    Popup,
    /** Cápsula mínima arriba que se expande al tocarla. */
    Mini,
}

/** Tono elegido por el usuario: [uri] (content:// o file://) y nombre visible. */
data class CustomTone(val uri: String, val title: String)

/** Paletas propias de Vínculo. */
enum class Palette { Nocturno, Turquesa, Indigo, Coral }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val palette: Palette = Palette.Nocturno,
    val dynamicColor: Boolean = false,
    /** Negro puro en modo oscuro (ahorra batería en pantallas OLED). Activado de serie. */
    val amoled: Boolean = true,
    /** Pedir informe de entrega al operador al enviar SMS/MMS. */
    val deliveryReports: Boolean = true,
    /** Mostrar el texto del mensaje en las notificaciones. */
    val notificationPreview: Boolean = true,
    /** Pedir huella/rostro/PIN del dispositivo para abrir Mensajes. */
    val lockMessaging: Boolean = false,
    /** Llamar directamente desde el marcador (requiere permiso de llamadas). */
    val directCall: Boolean = true,
    /**
     * Número propio escrito por el usuario, para no incluirse a sí mismo en los grupos MMS
     * cuando el operador no lo guarda en la SIM (o sin permiso para leerlo). Vacío = no indicado.
     */
    val myNumber: String = "",
    /** El usuario descartó el aviso para activar las notificaciones de mensajes. */
    val notificationPromptDismissed: Boolean = false,

    // ---------------------------------------------------------------- llamadas
    val incomingCallStyle: IncomingCallStyle = IncomingCallStyle.FullScreen,
    /** Tono de llamada: vacío = el predeterminado de Android. */
    val callRingtone: String = "",
    /** Vibrar mientras suena una llamada (si el modo de sonido de Android lo permite). */
    val vibrateOnRing: Boolean = true,
    /** Si el volumen del tono está bajo, subirlo mientras suena una llamada (y devolverlo después). */
    val ringVolumeBoost: Boolean = false,
    /** Volumen mínimo del tono de llamada con [ringVolumeBoost], en porcentaje (10–100). */
    val ringVolumeLevel: Int = 80,
    /** Vibración a la máxima intensidad al sonar una llamada. */
    val strongVibration: Boolean = false,
    /** Durante una llamada, al salir de la pantalla de llamada, mostrar la cápsula flotante. */
    val ongoingCapsule: Boolean = true,
    /** Apagar la pantalla al acercar el teléfono a la oreja. */
    val proximitySensor: Boolean = true,
    /** Animaciones (órbita y pulsos) en la pantalla de llamada. */
    val callAnimations: Boolean = true,
    /** Respuestas por SMS al rechazar; vacía = las de serie. */
    val callQuickReplies: List<String> = emptyList(),

    // ---------------------------------------------------------------- mensajes
    /** Tono de mensaje: vacío = predeterminado de Android; [SILENT_TONE] = sin sonido. */
    val messageTone: String = "",
    /** Tonos añadidos desde archivos del teléfono (para llamadas y mensajes). */
    val customTones: List<CustomTone> = emptyList(),
    /** Detectar códigos de verificación en los SMS y ofrecer «Copiar código». */
    val otpDetection: Boolean = true,
    /** Detectar también códigos en notificaciones de otras apps (requiere acceso a notificaciones). */
    val otpOtherApps: Boolean = true,

    /** Números propios escritos a mano por ranura de SIM («0» = SIM 1, «1» = SIM 2). */
    val simNumbers: Map<Int, String> = emptyMap(),
    /** Origen de cada número guardado (a mano o confirmado del operador). Sin entrada = a mano. */
    val simNumberOrigins: Map<Int, app.vinculo.core.model.NumberOrigin> = emptyMap(),
    /**
     * Operador elegido a mano por ranura (clave de OperatorRegistry) cuando la detección
     * automática falla. Sin entrada = automático.
     */
    val simOperators: Map<Int, String> = emptyMap(),
    /**
     * Menús USSD (Tigo Money…) por la app de Teléfono del fabricante. null = automático: sí en
     * Samsung, donde el envío desde otra app muestra además «Problema de conexión…» (ADR-0020).
     */
    val ussdMenusViaSystemApp: Boolean? = null,
) {
    companion object {
        const val SILENT_TONE = "silencio"
    }
}

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "ajustes")

/** Preferencias de la app guardadas localmente con DataStore. */
class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            themeMode = p[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.System,
            palette = p[KEY_PALETTE]?.let { runCatching { Palette.valueOf(it) }.getOrNull() } ?: Palette.Nocturno,
            dynamicColor = p[KEY_DYNAMIC] ?: false,
            amoled = p[KEY_AMOLED] ?: true,
            deliveryReports = p[KEY_DELIVERY] ?: true,
            notificationPreview = p[KEY_PREVIEW] ?: true,
            lockMessaging = p[KEY_LOCK] ?: false,
            directCall = p[KEY_DIRECT_CALL] ?: true,
            myNumber = p[KEY_MY_NUMBER].orEmpty(),
            notificationPromptDismissed = p[KEY_NOTIF_PROMPT] ?: false,
            incomingCallStyle = p[KEY_CALL_STYLE]?.let { runCatching { IncomingCallStyle.valueOf(it) }.getOrNull() }
                ?: IncomingCallStyle.FullScreen,
            callRingtone = p[KEY_CALL_TONE].orEmpty(),
            vibrateOnRing = p[KEY_VIBRATE_RING] ?: true,
            proximitySensor = p[KEY_PROXIMITY] ?: true,
            ringVolumeBoost = p[KEY_RING_BOOST] ?: false,
            ongoingCapsule = p[KEY_ONGOING_CAPSULE] ?: true,
            ringVolumeLevel = (p[KEY_RING_LEVEL] ?: 80).coerceIn(10, 100),
            strongVibration = p[KEY_STRONG_VIBRATION] ?: false,
            callAnimations = p[KEY_CALL_ANIM] ?: true,
            callQuickReplies = p[KEY_QUICK_REPLIES]?.split(SEP)?.filter(String::isNotBlank).orEmpty(),
            messageTone = p[KEY_MSG_TONE].orEmpty(),
            customTones = p[KEY_CUSTOM_TONES].orEmpty().mapNotNull { entry ->
                val parts = entry.split(SEP, limit = 2)
                if (parts.size == 2) CustomTone(uri = parts[1], title = parts[0]) else null
            }.sortedBy { it.title.lowercase() },
            otpDetection = p[KEY_OTP] ?: true,
            otpOtherApps = p[KEY_OTP_OTHERS] ?: true,
            simNumbers = buildMap {
                for (slot in 0..3) p[stringPreferencesKey("numero_sim_$slot")]?.takeIf(String::isNotBlank)?.let { put(slot, it) }
            },
            simNumberOrigins = buildMap {
                for (slot in 0..3) {
                    p[stringPreferencesKey("origen_numero_sim_$slot")]
                        ?.let { runCatching { app.vinculo.core.model.NumberOrigin.valueOf(it) }.getOrNull() }
                        ?.let { put(slot, it) }
                }
            },
            ussdMenusViaSystemApp = p[stringPreferencesKey("menus_ussd_sistema")]?.toBooleanStrictOrNull(),
            simOperators = buildMap {
                for (slot in 0..3) p[stringPreferencesKey("operador_sim_$slot")]?.takeIf(String::isNotBlank)?.let { put(slot, it) }
            },
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[KEY_THEME] = mode.name }
    }
    suspend fun setPalette(palette: Palette) {
        store.edit { it[KEY_PALETTE] = palette.name }
    }
    suspend fun setDynamicColor(enabled: Boolean) {
        store.edit { it[KEY_DYNAMIC] = enabled }
    }

    suspend fun setAmoled(enabled: Boolean) {
        store.edit { it[KEY_AMOLED] = enabled }
    }

    suspend fun setDeliveryReports(enabled: Boolean) { store.edit { it[KEY_DELIVERY] = enabled } }
    suspend fun setNotificationPreview(enabled: Boolean) { store.edit { it[KEY_PREVIEW] = enabled } }
    suspend fun setLockMessaging(enabled: Boolean) { store.edit { it[KEY_LOCK] = enabled } }
    suspend fun setDirectCall(enabled: Boolean) { store.edit { it[KEY_DIRECT_CALL] = enabled } }
    suspend fun setMyNumber(number: String) { store.edit { it[KEY_MY_NUMBER] = number.trim() } }
    suspend fun setNotificationPromptDismissed(dismissed: Boolean) { store.edit { it[KEY_NOTIF_PROMPT] = dismissed } }

    suspend fun setIncomingCallStyle(style: IncomingCallStyle) { store.edit { it[KEY_CALL_STYLE] = style.name } }
    suspend fun setCallRingtone(uri: String) { store.edit { it[KEY_CALL_TONE] = uri } }
    suspend fun setMessageTone(uri: String) { store.edit { it[KEY_MSG_TONE] = uri } }
    suspend fun setVibrateOnRing(enabled: Boolean) { store.edit { it[KEY_VIBRATE_RING] = enabled } }
    suspend fun setOngoingCapsule(enabled: Boolean) { store.edit { it[KEY_ONGOING_CAPSULE] = enabled } }
    suspend fun setRingVolumeBoost(enabled: Boolean) { store.edit { it[KEY_RING_BOOST] = enabled } }
    suspend fun setRingVolumeLevel(percent: Int) { store.edit { it[KEY_RING_LEVEL] = percent.coerceIn(10, 100) } }
    suspend fun setStrongVibration(enabled: Boolean) { store.edit { it[KEY_STRONG_VIBRATION] = enabled } }
    suspend fun setProximitySensor(enabled: Boolean) { store.edit { it[KEY_PROXIMITY] = enabled } }
    suspend fun setCallAnimations(enabled: Boolean) { store.edit { it[KEY_CALL_ANIM] = enabled } }
    suspend fun setOtpDetection(enabled: Boolean) { store.edit { it[KEY_OTP] = enabled } }
    suspend fun setOtpOtherApps(enabled: Boolean) { store.edit { it[KEY_OTP_OTHERS] = enabled } }

    suspend fun setCallQuickReplies(replies: List<String>) {
        store.edit { it[KEY_QUICK_REPLIES] = replies.map { r -> r.replace(SEP, " ").trim() }.filter(String::isNotBlank).joinToString(SEP) }
    }

    suspend fun addCustomTone(tone: CustomTone) {
        store.edit { p ->
            val others = p[KEY_CUSTOM_TONES].orEmpty().filterNot { it.endsWith(SEP + tone.uri) }
            p[KEY_CUSTOM_TONES] = others.toSet() + (tone.title.replace(SEP, " ") + SEP + tone.uri)
        }
    }

    suspend fun removeCustomTone(uri: String) {
        store.edit { p ->
            p[KEY_CUSTOM_TONES] = p[KEY_CUSTOM_TONES].orEmpty().filterNot { it.endsWith(SEP + uri) }.toSet()
            if (p[KEY_CALL_TONE] == uri) p.remove(KEY_CALL_TONE)
            if (p[KEY_MSG_TONE] == uri) p.remove(KEY_MSG_TONE)
        }
    }

    /** Operador de la ranura [slot] elegido a mano; vacío = detección automática. */
    /** null vuelve al modo automático. */
    suspend fun setUssdMenusViaSystemApp(value: Boolean?) {
        store.edit { p ->
            val key = stringPreferencesKey("menus_ussd_sistema")
            if (value == null) p.remove(key) else p[key] = value.toString()
        }
    }

    suspend fun setSimOperator(slot: Int, operatorKey: String) {
        store.edit { p ->
            val key = stringPreferencesKey("operador_sim_$slot")
            if (operatorKey.isBlank()) p.remove(key) else p[key] = operatorKey
        }
    }

    /** Número de la SIM de la ranura [slot] (0 = SIM 1) escrito a mano; vacío lo borra. */
    suspend fun setSimNumber(slot: Int, number: String, origin: app.vinculo.core.model.NumberOrigin = app.vinculo.core.model.NumberOrigin.Manual) {
        store.edit { p ->
            val key = stringPreferencesKey("numero_sim_$slot")
            val originKey = stringPreferencesKey("origen_numero_sim_$slot")
            if (number.isBlank()) {
                p.remove(key)
                p.remove(originKey)
            } else {
                p[key] = number.trim()
                p[originKey] = origin.name
            }
        }
    }

    private companion object {
        const val SEP = "\u001F"
        val KEY_CALL_STYLE = stringPreferencesKey("llamada_entrante_estilo")
        val KEY_CALL_TONE = stringPreferencesKey("tono_llamada")
        val KEY_MSG_TONE = stringPreferencesKey("tono_mensaje")
        val KEY_CUSTOM_TONES = stringSetPreferencesKey("tonos_propios")
        val KEY_VIBRATE_RING = booleanPreferencesKey("vibrar_al_sonar")
        val KEY_PROXIMITY = booleanPreferencesKey("sensor_proximidad")
        val KEY_ONGOING_CAPSULE = booleanPreferencesKey("capsula_en_llamada")
        val KEY_RING_BOOST = booleanPreferencesKey("subir_volumen_llamada")
        val KEY_RING_LEVEL = androidx.datastore.preferences.core.intPreferencesKey("volumen_minimo_llamada")
        val KEY_STRONG_VIBRATION = booleanPreferencesKey("vibracion_intensa")
        val KEY_CALL_ANIM = booleanPreferencesKey("animaciones_llamada")
        val KEY_QUICK_REPLIES = stringPreferencesKey("respuestas_rapidas_llamada")
        val KEY_OTP = booleanPreferencesKey("detectar_codigos")
        val KEY_OTP_OTHERS = booleanPreferencesKey("codigos_otras_apps")
        val KEY_THEME = stringPreferencesKey("tema")
        val KEY_PALETTE = stringPreferencesKey("paleta")
        val KEY_DYNAMIC = booleanPreferencesKey("color_dinamico")
        val KEY_AMOLED = booleanPreferencesKey("amoled")
        val KEY_DELIVERY = booleanPreferencesKey("informes_entrega")
        val KEY_PREVIEW = booleanPreferencesKey("vista_previa_notificacion")
        val KEY_LOCK = booleanPreferencesKey("bloquear_mensajes")
        val KEY_DIRECT_CALL = booleanPreferencesKey("llamada_directa")
        val KEY_MY_NUMBER = stringPreferencesKey("mi_numero")
        val KEY_NOTIF_PROMPT = booleanPreferencesKey("aviso_notificaciones_descartado")
    }
}
