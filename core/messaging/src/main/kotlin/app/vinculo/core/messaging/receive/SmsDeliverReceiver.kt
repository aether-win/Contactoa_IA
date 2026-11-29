package app.vinculo.core.messaging.receive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import app.vinculo.core.messaging.Messaging

/**
 * Recibe los SMS entrantes. Android solo entrega SMS_DELIVER a la app predeterminada,
 * incluso con la app cerrada: el sistema despierta este receptor.
 */
class SmsDeliverReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        if (parts.isEmpty()) return

        val subscriptionId = intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra("subscription", SubscriptionManager.INVALID_SUBSCRIPTION_ID),
        )
        // Un SMS largo llega en varias partes; se juntan por remitente.
        val byAddress = parts.groupBy { it.displayOriginatingAddress.orEmpty() }

        goAsyncIo {
            val messaging = Messaging.get(context)
            byAddress.forEach { (address, pieces) ->
                val body = pieces.joinToString("") { it.displayMessageBody.orEmpty() }
                messaging.receiveSms(address, body, pieces.first().timestampMillis, subscriptionId)
            }
        }
    }
}
