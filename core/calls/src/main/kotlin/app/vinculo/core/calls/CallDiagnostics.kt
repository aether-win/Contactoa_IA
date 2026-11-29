package app.vinculo.core.calls

import android.content.Context

/**
 * Registro de la última llamada (modo de sonido, volumen, cómo se presentó), sin números ni
 * nombres. Se guarda en el teléfono para verlo en Ajustes de llamadas si algo no funciona.
 */
object CallDiagnostics {
    private const val FILE = "diagnostico_llamadas"
    private const val KEY = "ultima"

    fun save(context: Context) {
        val text = CallUi.traceText()
        if (text.isBlank()) return
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, text).apply()
    }

    fun last(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null).orEmpty()
}
