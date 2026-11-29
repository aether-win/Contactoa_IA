package app.vinculo.feature.messaging

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.role.SmsRole
import app.vinculo.feature.messaging.common.LockGate

/**
 * Muestra la mensajería solo si NEXORA es la app de SMS predeterminada.
 * Los permisos opcionales se piden en su contexto, nunca en lote al entrar:
 * notificaciones con un aviso en la lista de conversaciones, SIM al querer elegirla en el chat
 * y número propio desde «Mi número» en los ajustes de mensajes.
 */
@Composable
fun MessagingGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var held by remember { mutableStateOf(SmsRole.isHeld(context)) }

    LifecycleResumeEffect(Unit) {
        held = SmsRole.isHeld(context)
        onPauseOrDispose { }
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        held = SmsRole.isHeld(context)
    }

    if (!held) {
        EmptyState(
            icon = Icons.Rounded.Forum,
            title = stringResource(R.string.m_gate_title),
            message = stringResource(R.string.m_gate_message),
            actionLabel = stringResource(R.string.m_gate_button),
            onAction = { roleLauncher.launch(SmsRole.requestIntent(context)) },
        )
        return
    }

    val messaging = remember { Messaging.get(context) }
    val defaults = listOf(
        stringResource(R.string.q_default_1), stringResource(R.string.q_default_2), stringResource(R.string.q_default_3),
        stringResource(R.string.q_default_4), stringResource(R.string.q_default_5),
    )
    LaunchedEffect(Unit) {
        messaging.repository.seedQuickReplies(defaults)
    }
    // Protección opcional de toda la sección con huella/rostro/PIN.
    val settings by messaging.settings.settings.collectAsState(initial = null)
    val current = settings ?: return
    LockGate(locked = current.lockMessaging) { content() }
}
