package app.vinculo.feature.messaging.common

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.feature.messaging.R

/**
 * Sesión de desbloqueo de Mensajes: se pide huella/rostro/PIN una vez y se vuelve a
 * bloquear cuando la app pasa a segundo plano ([lock]).
 */
object MessagingSession {
    @Volatile var unlocked: Boolean = false
        private set
    /** Hilos protegidos ya desbloqueados en esta sesión. */
    private val unlockedThreads = HashSet<Long>()

    fun lock() {
        unlocked = false
        synchronized(unlockedThreads) { unlockedThreads.clear() }
    }

    internal fun markUnlocked() { unlocked = true }
    internal fun isThreadUnlocked(id: Long) = synchronized(unlockedThreads) { id in unlockedThreads }
    internal fun markThreadUnlocked(id: Long) = synchronized(unlockedThreads) { unlockedThreads += id }
}

/** Autentica con la biometría o el bloqueo de pantalla del dispositivo (sin guardar nada propio). */
internal object DeviceAuth {
    private val authenticators: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        else BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** ¿El teléfono tiene huella, rostro o bloqueo de pantalla configurado? */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(context: Context, title: String, onResult: (Boolean) -> Unit) {
        val activity = context.findActivity()
        if (activity == null || !isAvailable(context)) {
            // Sin bloqueo de pantalla no hay con qué proteger: se permite el acceso.
            onResult(true)
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onResult(false)
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    private tailrec fun Context.findActivity(): FragmentActivity? = when (this) {
        is FragmentActivity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}

/**
 * Muestra [content] solo tras autenticar, si [locked] es verdadero.
 * [threadId] distingue el desbloqueo de un chat concreto del de toda la sección.
 */
@Composable
fun LockGate(locked: Boolean, threadId: Long? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val alreadyOpen = !locked || (threadId == null && MessagingSession.unlocked) ||
        (threadId != null && MessagingSession.isThreadUnlocked(threadId))
    var open by remember(locked, threadId) { mutableStateOf(alreadyOpen) }
    val title = stringResource(R.string.m_lock_title)

    fun ask() = DeviceAuth.authenticate(context, title) { ok ->
        if (ok) {
            if (threadId == null) MessagingSession.markUnlocked() else MessagingSession.markThreadUnlocked(threadId)
            open = true
        }
    }

    if (open) {
        content()
        return
    }
    LaunchedEffect(locked, threadId) { ask() }
    EmptyState(
        icon = Icons.Rounded.Lock,
        title = stringResource(R.string.m_lock_title),
        message = stringResource(R.string.m_lock_message),
        actionLabel = stringResource(R.string.m_lock_button),
        onAction = { ask() },
    )
}
