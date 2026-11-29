package app.vinculo.core.messaging.send

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.receive.addressesFromUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * "Responder con un mensaje" al rechazar una llamada. Lo exige Android para ROLE_SMS.
 * Recibe la dirección en la URI (smsto:…) y el texto en EXTRA_TEXT.
 */
class HeadlessSmsSendService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val addresses = intent?.data?.let(::addressesFromUri).orEmpty()
        if (intent?.action != TelephonyManager.ACTION_RESPOND_VIA_MESSAGE || text.isNullOrBlank() || addresses.isEmpty()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        scope.launch {
            Messaging.get(this@HeadlessSmsSendService).sender.send(addresses, text)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
