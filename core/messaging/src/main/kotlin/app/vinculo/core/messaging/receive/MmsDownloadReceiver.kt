package app.vinculo.core.messaging.receive

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.vinculo.core.messaging.Messaging
import java.io.File

/** El sistema terminó (o no pudo) descargar un MMS. */
class MmsDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val transactionId = intent.getStringExtra(EXTRA_TRANSACTION) ?: return
        val file = intent.getStringExtra(EXTRA_FILE)?.let(::File)
        val ok = resultCode == Activity.RESULT_OK
        goAsyncIo {
            Messaging.get(context).onMmsDownloaded(transactionId, file?.takeIf { ok && it.length() > 0 })
            file?.delete()
        }
    }

    companion object {
        const val ACTION = "app.vinculo.messaging.MMS_DOWNLOADED"
        const val EXTRA_TRANSACTION = "transaccion"
        const val EXTRA_FILE = "archivo"
    }
}
