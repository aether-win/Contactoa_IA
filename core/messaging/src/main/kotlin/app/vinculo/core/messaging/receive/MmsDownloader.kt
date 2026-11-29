package app.vinculo.core.messaging.receive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import app.vinculo.core.data.VinculoFileProvider
import app.vinculo.core.messaging.local.PendingMms
import app.vinculo.core.messaging.local.PendingMmsDao
import app.vinculo.core.messaging.send.MmsSender
import java.io.File

/** Pide al sistema que descargue un MMS avisado por el operador. */
class MmsDownloader(context: Context, private val pending: PendingMmsDao, private val sender: MmsSender) {
    private val app = context.applicationContext

    suspend fun download(item: PendingMms) {
        pending.upsert(item.copy(downloading = true, attempts = item.attempts + 1))
        val file = File(VinculoFileProvider.dir(app, "mms"), "descarga-${item.transactionId.hashCode()}.pdu")
        file.delete()
        file.createNewFile()
        val uri = VinculoFileProvider.uriFor(app, file)
        sender.grantToPhone(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

        val intent = Intent(app, MmsDownloadReceiver::class.java)
            .setAction(MmsDownloadReceiver.ACTION)
            .setData(uri)
            .putExtra(MmsDownloadReceiver.EXTRA_TRANSACTION, item.transactionId)
            .putExtra(MmsDownloadReceiver.EXTRA_FILE, file.absolutePath)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val done = PendingIntent.getBroadcast(app, item.transactionId.hashCode(), intent, flags)
        try {
            sender.manager(item.subscriptionId).downloadMultimediaMessage(app, item.contentLocation, uri, null, done)
        } catch (e: Exception) {
            pending.upsert(item.copy(downloading = false, attempts = item.attempts + 1))
            file.delete()
        }
    }
}
