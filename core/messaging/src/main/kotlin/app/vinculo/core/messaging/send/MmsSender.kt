package app.vinculo.core.messaging.send

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import app.vinculo.core.data.VinculoFileProvider
import app.vinculo.core.messaging.telephony.MmsStore
import app.vinculo.core.mmspdu.PduWriter
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Adjunto elegido por el usuario. */
data class Attachment(val uri: Uri, val mimeType: String, val name: String)

class MmsTooLargeException(val maxBytes: Int) : Exception("El MMS supera el tamaño máximo del operador")

/**
 * Envía MMS reales (fotos, vídeo, audio, archivos, grupos) a través del sistema.
 * El sistema usa los datos móviles por su cuenta: Vínculo sigue sin permiso de Internet.
 */
class MmsSender(context: Context, private val store: MmsStore) {
    private val app = context.applicationContext

    /** Envía texto + adjuntos a [recipients]. Devuelve el hilo. */
    suspend fun send(
        recipients: List<String>,
        text: String,
        attachments: List<Attachment>,
        subscriptionId: Int,
        deliveryReport: Boolean,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val max = maxMessageSize(subscriptionId)
            val parts = buildParts(text, attachments, max)
            sendParts(recipients, parts, subscriptionId, deliveryReport)
        }
    }

    /** Reenvía un MMS ya guardado (reintento). */
    suspend fun resend(mmsId: Long, subscriptionId: Int, deliveryReport: Boolean): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val parts = store.readParts(mmsId)
            val recipients = store.recipients(mmsId)
            sendParts(recipients, parts, subscriptionId, deliveryReport)
        }
    }

    private fun sendParts(
        recipients: List<String>,
        parts: List<MmsStore.StoredPart>,
        requestedSub: Int,
        deliveryReport: Boolean,
    ): Long {
        require(recipients.isNotEmpty()) { "Sin destinatarios" }
        require(parts.isNotEmpty()) { "Mensaje vacío" }
        val subId = resolveSubscription(requestedSub)
        val threadId = Telephony.Threads.getOrCreateThreadId(app, recipients.toSet())
        val pdu = PduWriter.sendRequest(
            recipients = recipients,
            parts = parts.map { PduWriter.OutgoingPart(it.contentType, it.data, it.name ?: defaultName(it.contentType)) },
            requestDeliveryReport = deliveryReport,
        )
        val row = store.insertOutgoing(threadId, recipients, parts, subId)

        val file = File(VinculoFileProvider.dir(app, "mms"), "envio-${System.nanoTime()}.pdu")
        file.writeBytes(pdu)
        val contentUri = VinculoFileProvider.uriFor(app, file)
        grantToPhone(contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val intent = Intent(app, MmsSentReceiver::class.java)
            .setAction(MmsSentReceiver.ACTION)
            .setData(row ?: Uri.fromFile(file))
            .putExtra(MmsSentReceiver.EXTRA_ROW, row?.toString())
            .putExtra(MmsSentReceiver.EXTRA_FILE, file.absolutePath)
            .putExtra(MmsSentReceiver.EXTRA_THREAD, threadId)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val sent = PendingIntent.getBroadcast(app, file.name.hashCode(), intent, flags)
        try {
            manager(subId).sendMultimediaMessage(app, contentUri, null, null, sent)
        } catch (e: Exception) {
            row?.let { store.setBox(it, Telephony.Mms.MESSAGE_BOX_FAILED) }
            file.delete()
            throw e
        }
        return threadId
    }

    /** Envía al operador un PDU de control (p. ej. "MMS descargado"). Sin seguimiento. */
    fun sendControlPdu(pdu: ByteArray, subscriptionId: Int) {
        runCatching {
            val file = File(VinculoFileProvider.dir(app, "mms"), "control-${System.nanoTime()}.pdu")
            file.writeBytes(pdu)
            val uri = VinculoFileProvider.uriFor(app, file)
            grantToPhone(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            manager(resolveSubscription(subscriptionId)).sendMultimediaMessage(app, uri, null, null, null)
        }
    }

    // ------------------------------------------------------------------ adjuntos

    private fun buildParts(text: String, attachments: List<Attachment>, maxBytes: Int): List<MmsStore.StoredPart> {
        val parts = ArrayList<MmsStore.StoredPart>()
        val textBytes = text.trim().takeIf(String::isNotEmpty)?.toByteArray()
        // Presupuesto: se reserva espacio para texto, SMIL y cabeceras.
        val overhead = 2_048 + (textBytes?.size ?: 0)
        val images = attachments.filter { it.mimeType.startsWith("image/") && it.mimeType != "image/gif" }
        val others = attachments - images.toSet()

        val otherParts = others.map { a ->
            val data = app.contentResolver.openInputStream(a.uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("No se pudo leer ${a.name}")
            MmsStore.StoredPart(a.mimeType, data, a.name, null)
        }
        val used = overhead + otherParts.sumOf { it.data.size }
        if (used > maxBytes) throw MmsTooLargeException(maxBytes)

        // Las fotos se reducen hasta que todo quepa en el límite del operador.
        if (images.isNotEmpty()) {
            val perImage = (maxBytes - used) / images.size
            if (perImage < 8_000) throw MmsTooLargeException(maxBytes)
            images.forEach { a -> parts += MmsStore.StoredPart("image/jpeg", compressImage(a.uri, perImage), jpegName(a.name), null) }
        }
        parts += otherParts
        textBytes?.let { parts += MmsStore.StoredPart("text/plain", it, "texto.txt", 106) }
        return parts
    }

    private fun compressImage(uri: Uri, budget: Int): ByteArray {
        val resolver = app.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var maxSide = 1600
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalStateException("Imagen no válida")

        var bitmap = decoded
        var quality = 85
        while (true) {
            val scaled = scaleDown(bitmap, maxSide)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= budget) return out.toByteArray()
            if (quality > 45) quality -= 15 else { maxSide = (maxSide * 0.75).toInt(); quality = 75 }
            if (maxSide < 240) throw MmsTooLargeException(budget)
            bitmap = scaled
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt(), (bitmap.height * ratio).toInt(), true)
    }

    private fun jpegName(name: String) = name.substringBeforeLast('.') + ".jpg"

    private fun defaultName(type: String) = "archivo." + type.substringAfter('/').substringBefore(';').take(8)

    // ------------------------------------------------------------------ sistema

    /** Tamaño máximo del MMS según el operador (300 KB si no lo informa). */
    @Suppress("DEPRECATION")
    fun maxMessageSize(subscriptionId: Int): Int = runCatching {
        manager(resolveSubscription(subscriptionId)).carrierConfigValues.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, 300 * 1024)
    }.getOrDefault(300 * 1024).takeIf { it > 0 } ?: (300 * 1024)

    /** Concede al proceso de telefonía acceso al archivo (además de lo que hace SmsManager). */
    internal fun grantToPhone(uri: Uri, flag: Int) {
        listOf("com.android.phone", "com.android.mms.service").forEach { pkg ->
            runCatching { app.grantUriPermission(pkg, uri, flag) }
        }
    }

    private fun resolveSubscription(requested: Int): Int =
        if (requested != SubscriptionManager.INVALID_SUBSCRIPTION_ID) requested
        else SubscriptionManager.getDefaultSmsSubscriptionId()

    @Suppress("DEPRECATION")
    internal fun manager(subId: Int): SmsManager {
        val valid = subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = app.getSystemService(SmsManager::class.java)
            if (valid) base.createForSubscriptionId(subId) else base
        } else {
            if (valid) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
        }
    }

    companion object {
        /** Nombre visible de un archivo elegido con el selector del sistema. */
        fun displayName(context: Context, uri: Uri): String =
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment ?: "archivo"
    }
}
