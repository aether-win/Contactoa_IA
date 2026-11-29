package app.vinculo.core.calls

import android.content.Context
import android.os.Build
import android.provider.Settings
import app.vinculo.core.data.IncomingCallStyle
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Ventana flotante de llamada (tarjeta o cápsula) que dibuja :feature:incall sobre otras
 * apps. :core:calls no conoce ese módulo: la app la registra al arrancar en [CallUi.overlay].
 */
interface CallOverlay {
    /** Muestra la ventana de la llamada [callId] con el estilo pedido. */
    fun show(callId: String, style: IncomingCallStyle)
    fun hide()
}

object CallUi {
    @Volatile var overlay: CallOverlay? = null

    /** Última decisión de presentación (sin números ni nombres), para diagnóstico y pruebas. */
    @Volatile var lastPresentation: String = ""

    private val events = ArrayDeque<String>()
    private val start = android.os.SystemClock.elapsedRealtime()

    /** Registro breve de lo que hace la ventana de llamada (sin datos personales). */
    @Synchronized fun trace(event: String) {
        events.addLast("${(android.os.SystemClock.elapsedRealtime() - start) / 100 / 10.0}s $event")
        while (events.size > 30) events.removeFirst()
        android.util.Log.i("NexoraLlamada", event)
    }

    @Synchronized fun resetTrace() = events.clear()

    @Synchronized fun traceText(): String = events.joinToString(" | ")

    /** true mientras la ventana flotante (tarjeta o cápsula) está en pantalla. */
    val overlayVisible = MutableStateFlow(false)

    /** true mientras la pantalla de llamada completa está en primer plano. */
    val fullScreenVisible = MutableStateFlow(false)

    /** Permiso «Mostrar sobre otras aplicaciones» (necesario para la tarjeta y la cápsula). */
    fun canDrawOverlays(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
}
