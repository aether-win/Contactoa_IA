package app.vinculo.core.messaging.receive

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import app.vinculo.core.messaging.Messaging

/**
 * Aviso de MMS entrante (WAP push). Obligatorio para ROLE_SMS.
 * Fase 1: se avisa al usuario con honestidad; la descarga y lectura del MMS llegan en la fase 2.
 */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        Messaging.get(context).notifier.notifyMmsPending()
    }
}
