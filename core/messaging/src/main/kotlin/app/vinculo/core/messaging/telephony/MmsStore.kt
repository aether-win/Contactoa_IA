package app.vinculo.core.messaging.telephony

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.provider.Telephony.Mms
import app.vinculo.core.mmspdu.MessageType
import app.vinculo.core.mmspdu.MmsPdu
// Alias: la propiedad `app` de esta clase ocultaría el paquete app.vinculo.
import app.vinculo.core.mmspdu.Charsets as PduCharsets

/**
 * Guarda MMS en el proveedor del sistema (la app predeterminada debe hacerlo ella misma)
 * y lee sus partes. El contenido nunca se registra en logs.
 */
class MmsStore(context: Context) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver

    /** Parte para guardar o reenviar. */
    class StoredPart(val contentType: String, val data: ByteArray, val name: String?, val charset: Int?)

    /**
     * Guarda un m-retrieve-conf descargado. [selfNumbers] (números propios) se excluyen
     * de los participantes para que el hilo de grupo no incluya al propio usuario.
     */
    fun persistIncoming(pdu: MmsPdu, subscriptionId: Int, selfNumbers: List<String>): Long? {
        val h = pdu.headers
        val from = h.from.orEmpty()
        val others = (h.to + h.cc).map(::clean).filterNot { isSelf(it, selfNumbers) }
        // Si solo venía dirigido a mí, el hilo es 1 a 1 con el remitente; si no, es de grupo.
        val participants = (listOf(from) + others).filter(String::isNotBlank).distinctBy(::key).toSet()
            .ifEmpty { setOf(from.ifBlank { "?" }) }
        val threadId = Telephony.Threads.getOrCreateThreadId(app, participants)

        val now = System.currentTimeMillis() / 1000
        val values = ContentValues().apply {
            put(Mms.THREAD_ID, threadId)
            put(Mms.DATE, now)
            put(Mms.DATE_SENT, h.date ?: now)
            put(Mms.MESSAGE_BOX, Mms.MESSAGE_BOX_INBOX)
            put(Mms.READ, 0)
            put(Mms.SEEN, 0)
            put(Mms.MESSAGE_TYPE, MessageType.RETRIEVE_CONF)
            put(Mms.MMS_VERSION, h.version)
            put(Mms.MESSAGE_ID, h.messageId)
            put(Mms.TRANSACTION_ID, h.transactionId)
            h.subject?.let { put(Mms.SUBJECT, it); put(Mms.SUBJECT_CHARSET, UTF8) }
            put(Mms.CONTENT_TYPE, h.contentType?.mimeType ?: "application/vnd.wap.multipart.related")
            put(Mms.MESSAGE_CLASS, h.messageClass ?: "personal")
            put(Mms.MESSAGE_SIZE, pdu.parts.sumOf { it.data.size })
            put(Mms.SUBSCRIPTION_ID, subscriptionId)
            put(Mms.TEXT_ONLY, if (pdu.parts.all { it.contentType.startsWith("text/") || it.contentType == "application/smil" }) 1 else 0)
        }
        val uri = resolver.insert(Mms.Inbox.CONTENT_URI, values) ?: return null
        val id = ContentUris.parseId(uri)
        pdu.parts.forEach { writePart(id, StoredPart(it.contentType, it.data, it.fileName, it.charset), it.contentId, it.contentLocation) }
        writeAddress(id, from, PDU_FROM)
        h.to.forEach { writeAddress(id, clean(it), PDU_TO) }
        h.cc.forEach { writeAddress(id, clean(it), PDU_CC) }
        return threadId
    }

    /** Guarda un MMS saliente en la bandeja de salida antes de enviarlo. */
    fun insertOutgoing(threadId: Long, recipients: List<String>, parts: List<StoredPart>, subscriptionId: Int): Uri? {
        val now = System.currentTimeMillis() / 1000
        val values = ContentValues().apply {
            put(Mms.THREAD_ID, threadId)
            put(Mms.DATE, now)
            put(Mms.DATE_SENT, now)
            put(Mms.MESSAGE_BOX, Mms.MESSAGE_BOX_OUTBOX)
            put(Mms.READ, 1)
            put(Mms.SEEN, 1)
            put(Mms.MESSAGE_TYPE, MessageType.SEND_REQ)
            put(Mms.MMS_VERSION, 0x12)
            put(Mms.CONTENT_TYPE, "application/vnd.wap.multipart.related")
            put(Mms.MESSAGE_CLASS, "personal")
            put(Mms.MESSAGE_SIZE, parts.sumOf { it.data.size })
            put(Mms.SUBSCRIPTION_ID, subscriptionId)
            put(Mms.TEXT_ONLY, if (parts.all { it.contentType.startsWith("text/") }) 1 else 0)
        }
        val uri = resolver.insert(Mms.CONTENT_URI, values) ?: return null
        val id = ContentUris.parseId(uri)
        parts.forEach { writePart(id, it, null, null) }
        writeAddress(id, INSERT_ADDRESS_TOKEN, PDU_FROM)
        recipients.forEach { writeAddress(id, it, PDU_TO) }
        return uri
    }

    fun setBox(uri: Uri, box: Int) {
        runCatching { resolver.update(uri, ContentValues().apply { put(Mms.MESSAGE_BOX, box) }, null, null) }
    }

    /** Partes de un MMS guardado (para reintentar un envío fallido). */
    fun readParts(mmsId: Long): List<StoredPart> {
        val parts = ArrayList<StoredPart>()
        resolver.query(PART_URI, arrayOf("_id", "ct", "text", "name", "cl", "chset"), "mid = ?", arrayOf(mmsId.toString()), null)
            ?.use { c ->
                while (c.moveToNext()) {
                    val type = c.getString(1).orEmpty().lowercase()
                    if (type == "application/smil") continue
                    val data = if (type.startsWith("text/")) {
                        c.getString(2).orEmpty().toByteArray()
                    } else {
                        val partUri = ContentUris.withAppendedId(PART_URI, c.getLong(0))
                        resolver.openInputStream(partUri)?.use { it.readBytes() } ?: continue
                    }
                    parts += StoredPart(type, data, c.getString(3) ?: c.getString(4), if (c.isNull(5)) null else c.getInt(5))
                }
            }
        return parts
    }

    /** Destinatarios de un MMS saliente (para reintentar). */
    fun recipients(mmsId: Long): List<String> {
        val list = ArrayList<String>()
        resolver.query(Uri.parse("content://mms/$mmsId/addr"), arrayOf("address"), "type = $PDU_TO", null, null)
            ?.use { c -> while (c.moveToNext()) c.getString(0)?.let(list::add) }
        return list
    }

    /** Parte de un MMS que vuelve de una copia de seguridad. */
    class RestoredPart(
        val contentType: String,
        val name: String?,
        val contentLocation: String?,
        val contentId: String?,
        val data: ByteArray,
    )

    /**
     * Vuelve a guardar un MMS de una copia de seguridad en su conversación (creada con
     * [threadAddresses]). Devuelve false si el proveedor lo rechaza.
     */
    fun restore(
        threadAddresses: Set<String>,
        date: Long,
        dateSent: Long,
        box: Int,
        read: Boolean,
        subscriptionId: Int,
        subject: String?,
        addresses: List<Pair<String, Int>>,
        parts: List<RestoredPart>,
    ): Boolean {
        if (threadAddresses.isEmpty()) return false
        val threadId = runCatching { Telephony.Threads.getOrCreateThreadId(app, threadAddresses) }.getOrNull() ?: return false
        val values = ContentValues().apply {
            put(Mms.THREAD_ID, threadId)
            put(Mms.DATE, date)
            put(Mms.DATE_SENT, dateSent)
            put(Mms.MESSAGE_BOX, box)
            put(Mms.READ, if (read) 1 else 0)
            put(Mms.SEEN, 1)
            put(Mms.MESSAGE_TYPE, if (box == Mms.MESSAGE_BOX_INBOX) MessageType.RETRIEVE_CONF else MessageType.SEND_REQ)
            put(Mms.MMS_VERSION, 0x12)
            subject?.let { put(Mms.SUBJECT, it); put(Mms.SUBJECT_CHARSET, UTF8) }
            put(Mms.CONTENT_TYPE, "application/vnd.wap.multipart.related")
            put(Mms.MESSAGE_CLASS, "personal")
            put(Mms.MESSAGE_SIZE, parts.sumOf { it.data.size })
            put(Mms.SUBSCRIPTION_ID, subscriptionId)
            put(Mms.TEXT_ONLY, if (parts.all { it.contentType.startsWith("text/") || it.contentType == "application/smil" }) 1 else 0)
        }
        val uri = runCatching { resolver.insert(Mms.CONTENT_URI, values) }.getOrNull() ?: return false
        val id = ContentUris.parseId(uri)
        parts.forEach { writePart(id, StoredPart(it.contentType, it.data, it.name, UTF8), it.contentId, it.contentLocation) }
        addresses.forEach { (address, type) -> writeAddress(id, address, type) }
        return true
    }

    private fun writePart(mmsId: Long, part: StoredPart, contentId: String?, contentLocation: String?) {
        val type = part.contentType.lowercase()
        val isText = type.startsWith("text/") || type == "application/smil"
        val values = ContentValues().apply {
            put("mid", mmsId)
            put("ct", type)
            part.name?.let { put("name", it); put("cl", it); put("fn", it) }
            contentId?.let { put("cid", it) }
            contentLocation?.let { put("cl", it) }
            if (isText) {
                put("chset", UTF8)
                val charset = PduCharsets.forMib(part.charset ?: UTF8)
                put("text", String(part.data, charset))
            }
        }
        val partUri = resolver.insert(Uri.parse("content://mms/$mmsId/part"), values) ?: return
        if (!isText) {
            resolver.openOutputStream(partUri)?.use { it.write(part.data) }
        }
    }

    private fun writeAddress(mmsId: Long, address: String, type: Int) {
        if (address.isBlank()) return
        val values = ContentValues().apply {
            put(Mms.Addr.ADDRESS, address)
            put(Mms.Addr.TYPE, type)
            put(Mms.Addr.CHARSET, UTF8)
        }
        runCatching { resolver.insert(Uri.parse("content://mms/$mmsId/addr"), values) }
    }

    private fun clean(address: String) = address.substringBefore("/TYPE=").trim()

    /** Compara por los últimos 8 dígitos (ignora prefijo de país y formato). */
    private fun key(address: String): String =
        address.filter(Char::isDigit).takeLast(8).ifEmpty { address.lowercase() }

    private fun isSelf(address: String, self: List<String>) = self.any { key(it) == key(address) }

    companion object {
        private val PART_URI: Uri = Uri.parse("content://mms/part")
        const val PDU_FROM = 137
        const val PDU_TO = 151
        const val PDU_CC = 130
        private const val UTF8 = 106
        private const val INSERT_ADDRESS_TOKEN = "insert-address-token"
    }
}
