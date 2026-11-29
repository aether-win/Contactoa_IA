package app.vinculo.core.messaging.send

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import app.vinculo.core.messaging.role.SmsRole
import app.vinculo.core.messaging.telephony.TelephonyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Envía SMS reales a través del operador con la SIM elegida. Divide los textos largos
 * en varias partes y registra el estado (enviando → enviado → entregado / fallido).
 */
class SmsSender(context: Context, private val store: TelephonyStore) {
    private val app = context.applicationContext

    /**
     * Envía [body] a cada dirección (SMS 1 a 1). Devuelve el id del hilo de la primera dirección.
     * @param subscriptionId SIM elegida; -1 = la predeterminada del sistema.
     */
    suspend fun send(
        addresses: List<String>,
        body: String,
        subscriptionId: Int = -1,
        deliveryReport: Boolean = true,
    ): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(body.isNotBlank()) { "Mensaje vacío" }
                require(addresses.isNotEmpty()) { "Sin destinatarios" }
                val subId = resolveSubscription(subscriptionId)
                val manager = managerFor(subId)
                var firstThread = -1L
                addresses.forEach { address ->
                    val threadId = store.threadIdFor(setOf(address))
                    if (firstThread < 0) firstThread = threadId
                    sendOne(manager, address, body, threadId, subId, deliveryReport)
                }
                firstThread
            }
        }

    private fun sendOne(manager: SmsManager, address: String, body: String, threadId: Long, subId: Int, deliveryReport: Boolean) {
        val parts = manager.divideMessage(body)
        // Siendo app predeterminada debemos escribir nosotros el mensaje en el proveedor.
        val rowUri: Uri? = if (SmsRole.isHeld(app)) store.insertOutgoing(address, body, threadId, subId) else null

        val sent = ArrayList<PendingIntent?>(parts.size)
        val delivered = ArrayList<PendingIntent?>(parts.size)
        parts.indices.forEach { index ->
            sent += rowUri?.let { statusIntent(SmsStatusReceiver.ACTION_SENT, it, index, parts.size, threadId, address) }
            delivered += rowUri?.takeIf { deliveryReport }?.let { statusIntent(SmsStatusReceiver.ACTION_DELIVERED, it, index, parts.size, threadId, address) }
        }
        try {
            if (parts.size == 1) {
                manager.sendTextMessage(address, null, parts[0], sent[0], delivered[0])
            } else {
                manager.sendMultipartTextMessage(address, null, parts, sent, delivered)
            }
        } catch (e: Exception) {
            rowUri?.let(store::markFailed)
            throw e
        }
    }

    private fun statusIntent(action: String, row: Uri, part: Int, total: Int, threadId: Long, address: String): PendingIntent {
        val intent = Intent(app, SmsStatusReceiver::class.java)
            .setAction(action)
            // La URI distinta por parte evita que Android fusione los PendingIntent.
            .setData(row.buildUpon().appendQueryParameter("parte", part.toString()).build())
            .putExtra(SmsStatusReceiver.EXTRA_ROW, row.toString())
            .putExtra(SmsStatusReceiver.EXTRA_PART, part)
            .putExtra(SmsStatusReceiver.EXTRA_TOTAL, total)
            .putExtra(SmsStatusReceiver.EXTRA_THREAD, threadId)
            .putExtra(SmsStatusReceiver.EXTRA_ADDRESS, address)
        // El informe de entrega llega con el PDU como extra: necesita un PendingIntent mutable.
        val mutability = if (action == SmsStatusReceiver.ACTION_DELIVERED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(app, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutability)
    }

    private fun resolveSubscription(requested: Int): Int =
        if (requested != SubscriptionManager.INVALID_SUBSCRIPTION_ID) requested
        else SubscriptionManager.getDefaultSmsSubscriptionId()

    @Suppress("DEPRECATION")
    private fun managerFor(subId: Int): SmsManager {
        val valid = subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = app.getSystemService(SmsManager::class.java)
            if (valid) base.createForSubscriptionId(subId) else base
        } else {
            if (valid) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
        }
    }
}
