package app.vinculo.core.messaging.receive

import android.content.BroadcastReceiver
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Ejecuta trabajo de fondo desde un receptor sin que el sistema lo mate a mitad (goAsync). */
internal fun BroadcastReceiver.goAsyncIo(block: suspend () -> Unit) {
    val pending = goAsync()
    receiverScope.launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

/** "smsto:+504 9999-8888,2233" → ["+504 9999-8888", "2233"]. */
fun addressesFromUri(uri: Uri): List<String> =
    Uri.decode(uri.schemeSpecificPart.orEmpty())
        .substringBefore('?')
        .split(',', ';')
        .map(String::trim)
        .filter(String::isNotEmpty)
