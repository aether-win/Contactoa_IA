package app.vinculo

import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import app.vinculo.feature.messaging.common.MessagingSession
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vinculo.core.data.AppSettings
import app.vinculo.core.data.Palette
import app.vinculo.core.data.ThemeMode
import app.vinculo.core.designsystem.component.LocalPhotoProvider
import app.vinculo.core.designsystem.component.PhotoProvider
import app.vinculo.core.designsystem.theme.VinculoPalette
import app.vinculo.core.designsystem.theme.VinculoTheme
import app.vinculo.navigation.ExternalRequest
import app.vinculo.navigation.VinculoNavHost

class MainActivity : FragmentActivity() {
    /** Momento en que la app pasó a segundo plano (para volver a bloquear Mensajes). */
    private var stoppedAt = 0L

    /** Petición externa pendiente (notificación, enlace sms:, compartir). */
    private var request by mutableStateOf<ExternalRequest?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        request = ExternalRequest.from(intent)
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        // Tras más de un minuto fuera de la app, Mensajes protegidos vuelve a pedir huella/PIN.
        if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 60_000) MessagingSession.lock()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) request = ExternalRequest.from(intent)
        val container = (application as VinculoApp).container

        setContent {
            val settings by container.settingsRepository.settings
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            val dark = when (settings.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            val photoProvider = remember {
                PhotoProvider { uri, size -> container.photoLoader.load(uri, size)?.asImageBitmap() }
            }

            VinculoTheme(
                darkTheme = dark,
                palette = settings.palette.toDesign(),
                dynamicColor = settings.dynamicColor,
                amoled = settings.amoled,
            ) {
                // Si la vez anterior la app se cerró por un error, se ofrece compartir el registro.
                var lastCrash by remember { mutableStateOf(CrashLog.read(this@MainActivity)) }
                lastCrash?.let { report ->
                    AlertDialog(
                        onDismissRequest = { CrashLog.clear(this@MainActivity); lastCrash = null },
                        title = { Text(stringResource(R.string.crash_title)) },
                        text = { Text(stringResource(R.string.crash_message)) },
                        confirmButton = {
                            TextButton(onClick = {
                                val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
                                runCatching { startActivity(Intent.createChooser(share, null)) }
                                CrashLog.clear(this@MainActivity)
                                lastCrash = null
                            }) { Text(stringResource(R.string.crash_share)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { CrashLog.clear(this@MainActivity); lastCrash = null }) {
                                Text(stringResource(R.string.crash_close))
                            }
                        },
                    )
                }
                CompositionLocalProvider(LocalPhotoProvider provides photoProvider) {
                    PermissionGate {
                        VinculoNavHost(
                            container = container,
                            settings = settings,
                            request = request,
                            onRequestHandled = { request = null },
                        )
                    }
                }
            }
        }
    }
}

internal fun Palette.toDesign(): VinculoPalette = when (this) {
    Palette.Nocturno -> VinculoPalette.Nocturno
    Palette.Turquesa -> VinculoPalette.Turquesa
    Palette.Indigo -> VinculoPalette.Indigo
    Palette.Coral -> VinculoPalette.Coral
}
