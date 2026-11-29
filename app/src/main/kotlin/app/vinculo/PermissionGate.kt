package app.vinculo

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.vinculo.core.designsystem.component.EmptyState

/**
 * Muestra [content] solo cuando hay permiso de lectura de contactos.
 * Antes de pedirlo explica para qué se usa; si se deniega de forma permanente,
 * ofrece abrir los ajustes del sistema.
 */
@Composable
fun PermissionGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    fun isGranted() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
        PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(isGranted()) }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) {
            val activity = context as? Activity
            permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_CONTACTS)
        }
    }

    // Al volver de los ajustes del sistema, comprobar de nuevo.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { granted = isGranted() }
    }

    if (granted) {
        content()
        return
    }

    Scaffold { padding ->
        if (permanentlyDenied) {
            EmptyState(
                icon = Icons.Rounded.Contacts,
                title = stringResource(R.string.permission_title),
                message = stringResource(R.string.permission_denied_message),
                actionLabel = stringResource(R.string.permission_settings),
                onAction = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                },
                modifier = Modifier.padding(padding),
            )
        } else {
            EmptyState(
                icon = Icons.Rounded.Contacts,
                title = stringResource(R.string.permission_title),
                message = stringResource(R.string.permission_message),
                actionLabel = stringResource(R.string.permission_grant),
                onAction = { launcher.launch(Manifest.permission.READ_CONTACTS) },
                modifier = Modifier.padding(padding),
            )
        }
    }
}
