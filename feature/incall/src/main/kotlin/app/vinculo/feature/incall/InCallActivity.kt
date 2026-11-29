package app.vinculo.feature.incall

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.telecom.CallAudioState
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.calls.CallManager
import app.vinculo.core.calls.CallPhase
import app.vinculo.core.calls.CallUi
import app.vinculo.core.data.IncomingCallStyle
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.Palette
import app.vinculo.core.data.PhotoLoader
import app.vinculo.core.data.SettingsRepository
import app.vinculo.core.designsystem.component.LocalPhotoProvider
import app.vinculo.core.designsystem.component.PhotoProvider
import app.vinculo.core.designsystem.theme.VinculoPalette
import app.vinculo.core.designsystem.theme.VinculoTheme
import kotlinx.coroutines.delay

/**
 * Pantalla de llamada de Nexora (entrante, saliente y en curso). La abren el servicio de
 * llamada o la notificación. Se ve sobre la pantalla de bloqueo y apaga la pantalla al
 * acercar el teléfono a la oreja (sensor de proximidad).
 */
class InCallActivity : ComponentActivity() {

    private var proximity: PowerManager.WakeLock? = null
    private var style = IncomingCallStyle.FullScreen
    /** El usuario pidió minimizar: al salir se muestra la cápsula sobre la otra app. */
    private var minimizing = false

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        answerFrom(intent)
    }

    /** Abierta desde «Contestar» del aviso emergente: se contesta al abrir. */
    private fun answerFrom(intent: Intent?) {
        intent?.getStringExtra(CallManager.EXTRA_ANSWER)?.let { id ->
            CallManager.answer(id)
            intent.removeExtra(CallManager.EXTRA_ANSWER)
        }
    }

    override fun onStart() {
        super.onStart()
        minimizing = false
        CallUi.fullScreenVisible.value = true
    }

    override fun onStop() {
        CallUi.fullScreenVisible.value = false
        // Al salir de la pantalla con una llamada en curso (botón minimizar o Inicio), en los
        // estilos de ventana flotante la llamada sigue en una cápsula sobre la otra app.
        val ongoing = CallManager.primary(CallManager.calls.value)?.takeIf { it.phase != CallPhase.Ended }
        if (ongoing != null && !isFinishing && (minimizing || style != IncomingCallStyle.FullScreen) &&
            CallUi.canDrawOverlays(this) && !isChangingConfigurations
        ) {
            CallUi.overlay?.show(ongoing.id, IncomingCallStyle.Mini)
        }
        super.onStop()
    }

    private fun minimize() {
        minimizing = true
        moveTaskToBack(true) // la llamada sigue; sin permiso de ventana flotante queda en la notificación
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val settingsRepository = SettingsRepository(this)
        val photos = PhotoLoader(contentResolver)
        if (savedInstanceState == null) answerFrom(intent)

        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val calls by CallManager.calls.collectAsStateWithLifecycle()
            val audio by CallManager.audio.collectAsStateWithLifecycle()
            val provider = remember { PhotoProvider { uri, size -> photos.load(uri, size)?.asImageBitmap() } }

            // Sin llamadas: se muestra «Llamada finalizada» un momento y se cierra.
            LaunchedEffect(calls.isEmpty()) {
                if (calls.isEmpty()) {
                    delay(1_400)
                    if (CallManager.calls.value.isEmpty()) finishAndRemoveTask()
                }
            }
            // Proximidad: solo con llamada activa y sonido por el auricular del teléfono.
            val earpieceActive = settings.proximitySensor &&
                calls.any { it.phase == CallPhase.Active || it.phase == CallPhase.Dialing } &&
                audio.route == CallAudioState.ROUTE_EARPIECE
            style = settings.incomingCallStyle
            LaunchedEffect(earpieceActive) { setProximity(earpieceActive) }

            VinculoTheme(darkTheme = true, palette = settings.palette.toDesign(), dynamicColor = settings.dynamicColor, amoled = settings.amoled) {
                CompositionLocalProvider(LocalPhotoProvider provides provider) {
                    InCallScreen(
                        calls = calls,
                        audio = audio,
                        options = InCallOptions(animations = settings.callAnimations, quickReplies = settings.callQuickReplies),
                        onMinimize = ::minimize,
                        onAddCall = {
                            packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
                        },
                    )
                }
            }
        }
    }

    private fun setProximity(on: Boolean) {
        val power = getSystemService(PowerManager::class.java) ?: return
        if (on) {
            if (proximity == null && power.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                proximity = power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "nexora:proximidad")
            }
            proximity?.takeIf { !it.isHeld }?.acquire(3 * 60 * 60 * 1000L)
        } else {
            proximity?.takeIf { it.isHeld }?.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
        }
    }

    override fun onDestroy() {
        setProximity(false)
        super.onDestroy()
    }
}

internal fun Palette.toDesign(): VinculoPalette = when (this) {
    Palette.Nocturno -> VinculoPalette.Nocturno
    Palette.Turquesa -> VinculoPalette.Turquesa
    Palette.Indigo -> VinculoPalette.Indigo
    Palette.Coral -> VinculoPalette.Coral
}
