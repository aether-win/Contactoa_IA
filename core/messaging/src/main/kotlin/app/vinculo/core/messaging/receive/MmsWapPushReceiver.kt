package app.vinculo.core.messaging.receive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import app.vinculo.core.messaging.Messaging

/**
 * Aviso de MMS entrante (WAP push). Obligatorio para ROLE_SMS. El aviso trae la dirección
 * donde el operador guarda el mensaje; Vínculo lo descarga con el sistema.
 */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        if (intent.type != "application/vnd.wap.mms-message") return
        val data = intent.getByteArrayExtra("data") ?: return
        val subscriptionId = intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra("subscription", SubscriptionManager.INVALID_SUBSCRIPTION_ID),
        )
        goAsyncIo { Messaging.get(context).onMmsNotification(data, subscriptionId) }
    }
}
