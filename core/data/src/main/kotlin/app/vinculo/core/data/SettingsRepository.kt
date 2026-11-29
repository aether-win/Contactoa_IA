package app.vinculo.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { System, Light, Dark }

/** Paletas propias de Vínculo. */
enum class Palette { Nocturno, Turquesa, Indigo, Coral }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val palette: Palette = Palette.Nocturno,
    val dynamicColor: Boolean = false,
    /** Negro puro en modo oscuro (ahorra batería en pantallas OLED). */
    val amoled: Boolean = false,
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
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "ajustes")

/** Preferencias de la app guardadas localmente con DataStore. */
class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            themeMode = p[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.System,
            palette = p[KEY_PALETTE]?.let { runCatching { Palette.valueOf(it) }.getOrNull() } ?: Palette.Nocturno,
            dynamicColor = p[KEY_DYNAMIC] ?: false,
            amoled = p[KEY_AMOLED] ?: false,
            deliveryReports = p[KEY_DELIVERY] ?: true,
            notificationPreview = p[KEY_PREVIEW] ?: true,
            lockMessaging = p[KEY_LOCK] ?: false,
            directCall = p[KEY_DIRECT_CALL] ?: true,
            myNumber = p[KEY_MY_NUMBER].orEmpty(),
            notificationPromptDismissed = p[KEY_NOTIF_PROMPT] ?: false,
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

    private companion object {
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
