package app.vinculo.feature.messaging

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.vinculo.core.designsystem.component.EmptyState
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.role.SmsRole
import app.vinculo.feature.messaging.common.LockGate

/**
 * Muestra la mensajería solo si Vínculo es la app de SMS predeterminada.
 * Los permisos opcionales (notificaciones, SIM) se piden después, una vez, sin bloquear.
 */
@Composable
fun MessagingGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var held by remember { mutableStateOf(SmsRole.isHeld(context)) }
    var askedOptional by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        held = SmsRole.isHeld(context)
        onPauseOrDispose { }
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        held = SmsRole.isHeld(context)
    }
    val optionalLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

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
        if (!askedOptional) {
            askedOptional = true
            val wanted = buildList {
                add(Manifest.permission.READ_PHONE_STATE) // elegir SIM en teléfonos con dos SIM
                add(Manifest.permission.READ_PHONE_NUMBERS) // excluirse a uno mismo de los grupos MMS
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            val missing = wanted.filter {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) optionalLauncher.launch(missing.toTypedArray())
        }
    }
    // Protección opcional de toda la sección con huella/rostro/PIN.
    val settings by messaging.settings.settings.collectAsState(initial = null)
    val current = settings ?: return
    LockGate(locked = current.lockMessaging) { content() }
}
