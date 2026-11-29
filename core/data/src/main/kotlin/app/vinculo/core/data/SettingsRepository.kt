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
enum class Palette { Turquesa, Indigo, Coral }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val palette: Palette = Palette.Turquesa,
    val dynamicColor: Boolean = false,
    /** Negro puro en modo oscuro (ahorra batería en pantallas OLED). */
    val amoled: Boolean = false,
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "ajustes")

/** Preferencias de la app guardadas localmente con DataStore. */
class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            themeMode = p[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.System,
            palette = p[KEY_PALETTE]?.let { runCatching { Palette.valueOf(it) }.getOrNull() } ?: Palette.Turquesa,
            dynamicColor = p[KEY_DYNAMIC] ?: false,
            amoled = p[KEY_AMOLED] ?: false,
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

    private companion object {
        val KEY_THEME = stringPreferencesKey("tema")
        val KEY_PALETTE = stringPreferencesKey("paleta")
        val KEY_DYNAMIC = booleanPreferencesKey("color_dinamico")
        val KEY_AMOLED = booleanPreferencesKey("amoled")
    }
}
