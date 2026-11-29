package app.vinculo.feature.incall

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.vinculo.core.calls.CallManager
import app.vinculo.core.calls.CallOverlay
import app.vinculo.core.calls.CallPhase
import app.vinculo.core.calls.CallUi
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.IncomingCallStyle
import app.vinculo.core.data.PhotoLoader
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.designsystem.component.LocalPhotoProvider
import app.vinculo.core.designsystem.component.PhotoProvider
import app.vinculo.core.designsystem.theme.VinculoTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Ventana flotante de llamada sobre otras apps (ADR-0015): la «ventana emergente pequeña»
 * (tarjeta) y la «mini ventana» (cápsula). Es una vista de Compose en una ventana
 * TYPE_APPLICATION_OVERLAY que solo ocupa su propio tamaño, no toma el foco y deja pasar
 * los toques de fuera: se puede seguir usando la app que estaba abierta. Requiere el
 * permiso «Mostrar sobre otras aplicaciones»; el servicio de llamada lo comprueba antes.
 */
class CallOverlayController(context: Context) : CallOverlay {
    private val app = context.applicationContext
    private val windows = app.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settingsRepository = SettingsRepository(app)
    private val photos = PhotoLoader(app.contentResolver)

    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var watcher: Job? = null
    /** Cambia con cada llamada mostrada: un cierre pendiente de la anterior no cierra la nueva. */
    @Volatile private var generation = 0

    /** Estilo y estado (abierta/cerrada) de la ventana actual. */
    internal val style = MutableStateFlow(IncomingCallStyle.Mini)
    internal val expanded = MutableStateFlow(false)

    override fun show(callId: String, style: IncomingCallStyle) {
        generation++
        CallUi.trace("mostrar $style")
        main.post { attach(style) }
    }

    override fun hide() {
        val g = generation
        main.post { if (g == generation) detach() }
    }

    private fun attach(newStyle: IncomingCallStyle) {
        style.value = if (newStyle == IncomingCallStyle.FullScreen) IncomingCallStyle.Mini else newStyle
        expanded.value = style.value == IncomingCallStyle.Popup
        if (view != null) {
            watch() // reinicia la vigilancia (cancela un cierre pendiente)
            CallUi.trace("ventana reutilizada")
            return
        }
        val wm = windows ?: return
        val lifecycleOwner = OverlayOwner().also { it.start() }
        val compose = ComposeView(app).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
                val provider = remember { PhotoProvider { uri, size -> photos.load(uri, size)?.asImageBitmap() } }
                VinculoTheme(darkTheme = true, palette = settings.palette.toDesign(), dynamicColor = settings.dynamicColor, amoled = settings.amoled) {
                    CompositionLocalProvider(LocalPhotoProvider provides provider) {
                        val currentStyle by style.collectAsStateWithLifecycle()
                        val open by expanded.collectAsStateWithLifecycle()
                        CallOverlayContent(
                            style = currentStyle,
                            expanded = open,
                            onExpandedChange = { expanded.value = it },
                            quickReplies = settings.callQuickReplies,
                            onOpenFullScreen = ::openFullScreen,
                        )
                    }
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = statusBarHeight() + (6 * app.resources.displayMetrics.density).toInt()
            title = "Nexora · llamada"
        }
        val added = runCatching { wm.addView(compose, params) }
        CallUi.trace("ventana añadida: " + (added.exceptionOrNull()?.javaClass?.simpleName ?: "sí"))
        if (added.isFailure) {
            lifecycleOwner.stop()
            return
        }
        view = compose
        owner = lifecycleOwner
        CallUi.overlayVisible.value = true
        watch()
        main.postDelayed({
            view?.let { v -> CallUi.trace("tamaño ${v.width}x${v.height} mostrada=${v.isShown}") }
        }, 1_500)
    }

    /** Se cierra sola al terminar la llamada o al abrirse la pantalla completa. */
    private fun watch() {
        watcher?.cancel()
        val g = generation
        watcher = scope.launch {
            combine(CallManager.calls, CallUi.fullScreenVisible) { calls, full -> calls to full }.collect { (calls, full) ->
                when {
                    full -> { CallUi.trace("cerrar: pantalla completa"); detach() }
                    calls.isEmpty() || calls.all { it.phase == CallPhase.Ended } -> {
                        delay(1_200) // deja ver «Llamada finalizada»
                        if (g == generation && CallManager.calls.value.none { it.phase != CallPhase.Ended }) {
                            CallUi.trace("cerrar: llamada terminada")
                            detach()
                        }
                    }
                }
            }
        }
    }

    private fun detach() {
        watcher?.cancel()
        watcher = null
        view?.let { v -> runCatching { windows?.removeViewImmediate(v) } }
        view = null
        CallUi.overlayVisible.value = false
        owner?.stop()
        owner = null
    }

    internal fun openFullScreen() {
        // Primero la actividad (mientras la ventana sigue visible: Android lo permite), luego se cierra.
        runCatching {
            app.startActivity(
                android.content.Intent().setClassName(app, CallManager.IN_CALL_ACTIVITY)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
                // Entrada suave (fundido) en lugar del salto de ventana.
                android.app.ActivityOptions.makeCustomAnimation(app, android.R.anim.fade_in, android.R.anim.fade_out).toBundle(),
            )
        }
        detach()
    }

    private fun statusBarHeight(): Int {
        val id = app.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) app.resources.getDimensionPixelSize(id) else 0
    }
}

/** Ciclo de vida mínimo para que Compose funcione en una ventana sin actividad. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    fun start() {
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
