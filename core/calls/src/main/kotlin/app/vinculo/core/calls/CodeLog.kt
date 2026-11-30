package app.vinculo.core.calls

import android.content.Context
import app.vinculo.core.data.SimLine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro de los últimos envíos de códigos (solo en este teléfono, sin datos personales más
 * allá del código y la SIM). Sirve para diagnosticar fallos que dependen del equipo o del
 * operador: Ajustes → Códigos del operador → ⋮ → Registro de envíos.
 */
object CodeLog {
    private const val PREFS = "codigos_registro"
    private const val KEY = "entradas"
    private const val MAX = 40

    fun add(context: Context, code: String, sim: SimLine?, path: String, outcome: CodeOutcome) {
        val time = SimpleDateFormat("dd/MM HH:mm:ss", Locale.ROOT).format(Date())
        val simText = sim?.let { "SIM ${it.slot + 1} (sub ${it.subscriptionId}, ${it.mcc}-${it.mnc})" } ?: "SIM por defecto"
        val result = when (outcome) {
            is CodeOutcome.Response -> "respuesta (${outcome.text.length} caracteres${if (outcome.menu) ", menú" else ""})"
            is CodeOutcome.HandedOff -> "entregado: ${outcome.method}"
            is CodeOutcome.Failed -> "fallo: ${outcome.error}"
        }
        val line = "$time · $code · $simText · $path → $result"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = prefs.getString(KEY, "").orEmpty().lines().filter(String::isNotBlank)
        prefs.edit().putString(KEY, (listOf(line) + old).take(MAX).joinToString("\n")).apply()
    }

    fun entries(context: Context): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty().lines().filter(String::isNotBlank)

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
