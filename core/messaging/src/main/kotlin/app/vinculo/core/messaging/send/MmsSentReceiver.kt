package app.vinculo.core.messaging.send

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.receive.goAsyncIo
import java.io.File

/** Resultado del envío de un MMS: pasa el mensaje a "enviado" o "fallido". */
class MmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ok = resultCode == Activity.RESULT_OK
        val row = intent.getStringExtra(EXTRA_ROW)?.let(Uri::parse)
        val file = intent.getStringExtra(EXTRA_FILE)?.let(::File)
        val threadId = intent.getLongExtra(EXTRA_THREAD, -1)
        goAsyncIo {
            val messaging = Messaging.get(context)
            row?.let { messaging.mmsStore.setBox(it, if (ok) Telephony.Mms.MESSAGE_BOX_SENT else Telephony.Mms.MESSAGE_BOX_FAILED) }
            if (!ok) messaging.notifier.notifyFailed(threadId, messaging.store.addressesOf(threadId).joinToString(", "))
            file?.delete()
        }
    }

    companion object {
        const val ACTION = "app.vinculo.messaging.MMS_SENT"
        const val EXTRA_ROW = "fila"
        const val EXTRA_FILE = "archivo"
        const val EXTRA_THREAD = "hilo"
    }
}
