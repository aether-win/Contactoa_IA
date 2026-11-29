package app.vinculo.core.messaging.send

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsMessage
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.receive.goAsyncIo

/** Recibe del sistema el resultado de cada envío y el informe de entrega. */
class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val row = intent.getStringExtra(EXTRA_ROW)?.let(Uri::parse) ?: return
        val part = intent.getIntExtra(EXTRA_PART, 0)
        val total = intent.getIntExtra(EXTRA_TOTAL, 1)
        val ok = resultCode == Activity.RESULT_OK
        val messaging = Messaging.get(context)

        when (intent.action) {
            ACTION_SENT -> goAsyncIo {
                if (!ok) {
                    messaging.store.markFailed(row)
                    messaging.notifier.notifyFailed(
                        threadId = intent.getLongExtra(EXTRA_THREAD, -1),
                        address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty(),
                    )
                } else if (part == total - 1) {
                    messaging.store.markSentIfPending(row)
                }
            }
            ACTION_DELIVERED -> goAsyncIo {
                val pdu = intent.getByteArrayExtra("pdu") ?: return@goAsyncIo
                val format = intent.getStringExtra("format")
                val status = runCatching { SmsMessage.createFromPdu(pdu, format)?.status }.getOrNull() ?: return@goAsyncIo
                // TP-Status (3GPP TS 23.040): 0 entregado; 0x20–0x3F aún pendiente; ≥ 0x40 fallido.
                when {
                    status == 0 -> if (part == total - 1) messaging.store.markDelivery(row, delivered = true)
                    status >= 0x40 -> messaging.store.markDelivery(row, delivered = false)
                }
            }
        }
    }

    companion object {
        const val ACTION_SENT = "app.vinculo.messaging.SMS_SENT"
        const val ACTION_DELIVERED = "app.vinculo.messaging.SMS_DELIVERED"
        const val EXTRA_ROW = "fila"
        const val EXTRA_PART = "parte"
        const val EXTRA_TOTAL = "total"
        const val EXTRA_THREAD = "hilo"
        const val EXTRA_ADDRESS = "direccion"
    }
}
