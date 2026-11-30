package app.vinculo.core.messaging.telephony

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import app.vinculo.core.messaging.model.DeliveryStatus
import app.vinculo.core.messaging.model.Message
import app.vinculo.core.messaging.model.MmsPart

/**
 * Acceso directo al proveedor de SMS/MMS del sistema. Leer requiere READ_SMS; escribir,
 * ser la app de SMS predeterminada. Ningún método registra el contenido de los mensajes.
 */
class TelephonyStore(context: Context) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver

    /** Fila cruda de la tabla de hilos. */
    data class ThreadRow(
        val threadId: Long,
        val addresses: List<String>,
        val snippet: String,
        val date: Long,
        val read: Boolean,
    )

    // ------------------------------------------------------------------ hilos

    fun threads(): List<ThreadRow> {
        val canonical = canonicalAddresses()
        val projection = arrayOf(
            Telephony.Threads._ID,
            Telephony.Threads.DATE,
            Telephony.Threads.RECIPIENT_IDS,
            Telephony.Threads.SNIPPET,
            Telephony.Threads.READ,
            Telephony.Threads.MESSAGE_COUNT,
        )
        val rows = ArrayList<ThreadRow>()
        safe {
            resolver.query(THREADS_URI, projection, null, null, "${Telephony.Threads.DATE} DESC")?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(5) == 0) continue // hilos vacíos que deja el sistema
                    val ids = c.getString(2).orEmpty().split(' ').mapNotNull(String::toLongOrNull)
                    rows += ThreadRow(
                        threadId = c.getLong(0),
                        addresses = ids.mapNotNull(canonical::get),
                        snippet = c.getString(3).orEmpty(),
                        date = c.getLong(1),
                        read = c.getInt(4) == 1,
                    )
                }
            }
        }
        return rows
    }

    /** Número de mensajes sin leer por hilo (SMS y MMS). */
    fun unreadCounts(): Map<Long, Int> {
        val counts = HashMap<Long, Int>()
        safe {
            resolver.query(Sms.Inbox.CONTENT_URI, arrayOf(Sms.THREAD_ID), "${Sms.READ} = 0", null, null)?.use { c ->
                while (c.moveToNext()) counts.merge(c.getLong(0), 1) { a, b -> a + b }
            }
            resolver.query(Mms.Inbox.CONTENT_URI, arrayOf(Mms.THREAD_ID), "${Mms.READ} = 0", null, null)?.use { c ->
                while (c.moveToNext()) counts.merge(c.getLong(0), 1) { a, b -> a + b }
            }
        }
        return counts
    }

    /**
     * Direcciones de un hilo, también si aún no tiene mensajes (chat nuevo abierto desde una
     * llamada o un enlace sms:). threads() salta los hilos vacíos, por eso se consulta directo.
     */
    fun addressesOf(threadId: Long): List<String> {
        val canonical = canonicalAddresses()
        var ids: List<Long> = emptyList()
        safe {
            resolver.query(
                THREADS_URI, arrayOf(Telephony.Threads.RECIPIENT_IDS),
                "${Telephony.Threads._ID} = ?", arrayOf(threadId.toString()), null,
            )?.use { c ->
                if (c.moveToFirst()) ids = c.getString(0).orEmpty().split(' ').mapNotNull(String::toLongOrNull)
            }
        }
        return ids.mapNotNull(canonical::get).ifEmpty { threads().firstOrNull { it.threadId == threadId }?.addresses.orEmpty() }
    }

    fun threadIdFor(addresses: Set<String>): Long = Telephony.Threads.getOrCreateThreadId(app, addresses)

    private fun canonicalAddresses(): Map<Long, String> {
        val map = HashMap<Long, String>()
        safe {
            resolver.query(CANONICAL_URI, arrayOf("_id", "address"), null, null, null)?.use { c ->
                while (c.moveToNext()) c.getString(1)?.let { map[c.getLong(0)] = it }
            }
        }
        return map
    }

    // ------------------------------------------------------------------ mensajes

    fun messages(threadId: Long): List<Message> =
        (smsMessages("${Sms.THREAD_ID} = ?", arrayOf(threadId.toString())) + mmsMessages(threadId))
            .sortedBy { it.date }

    /** Busca texto en todos los SMS (sin distinguir mayúsculas). */
    fun search(query: String, limit: Int = 200): List<Message> {
        val escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return smsMessages("${Sms.BODY} LIKE ? ESCAPE '\\'", arrayOf("%$escaped%"), "${Sms.DATE} DESC LIMIT $limit")
    }

    private fun smsMessages(selection: String, args: Array<String>, order: String = "${Sms.DATE} ASC"): List<Message> {
        val projection = arrayOf(
            Sms._ID, Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE, Sms.STATUS, Sms.READ, Sms.SUBSCRIPTION_ID,
        )
        val list = ArrayList<Message>()
        safe {
            resolver.query(Sms.CONTENT_URI, projection, selection, args, order)?.use { c ->
                while (c.moveToNext()) list += c.toSms()
            }
        }
        return list
    }

    private fun Cursor.toSms(): Message {
        val type = getInt(5)
        val incoming = type == Sms.MESSAGE_TYPE_INBOX
        return Message(
            id = getLong(0),
            threadId = getLong(1),
            address = getString(2).orEmpty(),
            body = getString(3).orEmpty(),
            date = getLong(4),
            isIncoming = incoming,
            status = if (incoming) DeliveryStatus.None else smsStatus(type, getInt(6)),
            subscriptionId = if (isNull(8)) -1 else getInt(8),
            isRead = getInt(7) == 1,
        )
    }

    private fun smsStatus(type: Int, status: Int): DeliveryStatus = when (type) {
        Sms.MESSAGE_TYPE_FAILED -> DeliveryStatus.Failed
        Sms.MESSAGE_TYPE_OUTBOX, Sms.MESSAGE_TYPE_QUEUED -> DeliveryStatus.Sending
        Sms.MESSAGE_TYPE_SENT -> when {
            status == Sms.STATUS_COMPLETE -> DeliveryStatus.Delivered
            status >= Sms.STATUS_FAILED -> DeliveryStatus.Failed
            else -> DeliveryStatus.Sent
        }
        else -> DeliveryStatus.Sent
    }

    private fun mmsMessages(threadId: Long): List<Message> {
        val list = ArrayList<Message>()
        val projection = arrayOf(Mms._ID, Mms.DATE, Mms.MESSAGE_BOX, Mms.READ, Mms.SUBSCRIPTION_ID)
        safe {
            resolver.query(Mms.CONTENT_URI, projection, "${Mms.THREAD_ID} = ?", arrayOf(threadId.toString()), null)
                ?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val box = c.getInt(2)
                        val incoming = box == Mms.MESSAGE_BOX_INBOX
                        val parts = mmsParts(id)
                        list += Message(
                            id = id,
                            threadId = threadId,
                            address = if (incoming) mmsSender(id) else "",
                            body = parts.filter { it.isText }.mapNotNull { it.text }.joinToString("\n"),
                            date = c.getLong(1) * 1000, // MMS guarda segundos
                            isIncoming = incoming,
                            status = when (box) {
                                Mms.MESSAGE_BOX_INBOX -> DeliveryStatus.None
                                Mms.MESSAGE_BOX_OUTBOX -> DeliveryStatus.Sending
                                Mms.MESSAGE_BOX_FAILED -> DeliveryStatus.Failed
                                else -> DeliveryStatus.Sent
                            },
                            subscriptionId = if (c.isNull(4)) -1 else c.getInt(4),
                            isRead = c.getInt(3) == 1,
                            isMms = true,
                            parts = parts.filterNot { it.contentType == "application/smil" },
                        )
                    }
                }
        }
        return list
    }

    private fun mmsParts(mmsId: Long): List<MmsPart> {
        val parts = ArrayList<MmsPart>()
        resolver.query(MMS_PART_URI, arrayOf("_id", "ct", "text", "name", "cl"), "mid = ?", arrayOf(mmsId.toString()), null)
            ?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    parts += MmsPart(
                        id = id,
                        contentType = c.getString(1).orEmpty().lowercase(),
                        text = c.getString(2),
                        uri = ContentUris.withAppendedId(MMS_PART_URI, id).toString(),
                        name = c.getString(3) ?: c.getString(4),
                    )
                }
            }
        return parts
    }

    private fun mmsSender(mmsId: Long): String {
        val uri = Uri.parse("content://mms/$mmsId/addr")
        resolver.query(uri, arrayOf("address", "type"), "type = $PDU_FROM", null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0).orEmpty()
        }
        return ""
    }

    // ------------------------------------------------------------------ escritura (app predeterminada)

    /** Guarda un SMS recibido. Devuelve el id de hilo. */
    fun insertIncoming(address: String, body: String, sentAt: Long, subscriptionId: Int): Long? {
        val values = ContentValues().apply {
            put(Sms.ADDRESS, address)
            put(Sms.BODY, body)
            put(Sms.DATE, System.currentTimeMillis())
            put(Sms.DATE_SENT, sentAt)
            put(Sms.READ, 0)
            put(Sms.SEEN, 0)
            put(Sms.TYPE, Sms.MESSAGE_TYPE_INBOX)
            put(Sms.SUBSCRIPTION_ID, subscriptionId)
        }
        val uri = resolver.insert(Sms.Inbox.CONTENT_URI, values) ?: return null
        return threadIdOfSms(uri)
    }

    /** Crea la fila "enviando" antes de entregar el SMS al operador. */
    fun insertOutgoing(address: String, body: String, threadId: Long, subscriptionId: Int): Uri? {
        val values = ContentValues().apply {
            put(Sms.ADDRESS, address)
            put(Sms.BODY, body)
            put(Sms.DATE, System.currentTimeMillis())
            put(Sms.READ, 1)
            put(Sms.SEEN, 1)
            put(Sms.TYPE, Sms.MESSAGE_TYPE_OUTBOX)
            put(Sms.STATUS, Sms.STATUS_PENDING)
            put(Sms.THREAD_ID, threadId)
            put(Sms.SUBSCRIPTION_ID, subscriptionId)
        }
        return resolver.insert(Sms.CONTENT_URI, values)
    }

    fun markSent(uri: Uri) = update(uri, ContentValues().apply { put(Sms.TYPE, Sms.MESSAGE_TYPE_SENT) })

    /** Marca "enviado" solo si sigue en la bandeja de salida (no pisa un fallo previo). */
    fun markSentIfPending(uri: Uri) {
        safe {
            resolver.update(
                uri, ContentValues().apply { put(Sms.TYPE, Sms.MESSAGE_TYPE_SENT) },
                "${Sms.TYPE} = ?", arrayOf(Sms.MESSAGE_TYPE_OUTBOX.toString()),
            )
        }
    }

    fun markFailed(uri: Uri) = update(uri, ContentValues().apply { put(Sms.TYPE, Sms.MESSAGE_TYPE_FAILED) })

    fun markDelivery(uri: Uri, delivered: Boolean) = update(
        uri,
        ContentValues().apply { put(Sms.STATUS, if (delivered) Sms.STATUS_COMPLETE else Sms.STATUS_FAILED) },
    )

    fun markThreadRead(threadId: Long) {
        val values = ContentValues().apply {
            put(Sms.READ, 1)
            put(Sms.SEEN, 1)
        }
        val where = "${Sms.THREAD_ID} = ? AND (${Sms.READ} = 0 OR ${Sms.SEEN} = 0)"
        safe { resolver.update(Sms.CONTENT_URI, values, where, arrayOf(threadId.toString())) }
        safe { resolver.update(Mms.CONTENT_URI, values, where, arrayOf(threadId.toString())) }
    }

    /**
     * Marca como leídos y vistos todos los SMS y MMS. Devuelve las filas que el proveedor dice
     * haber cambiado, o null si lo rechazó (sin rol de SMS predeterminada el sistema no deja escribir).
     */
    fun markAllRead(): Int? {
        val values = ContentValues().apply {
            put(Sms.READ, 1)
            put(Sms.SEEN, 1)
        }
        val where = "${Sms.READ} = 0 OR ${Sms.SEEN} = 0"
        val sms = safe { resolver.update(Sms.CONTENT_URI, values, where, null) }
        val mms = safe { resolver.update(Mms.CONTENT_URI, values, where, null) }
        if (sms == null && mms == null) return null
        return (sms ?: 0) + (mms ?: 0)
    }

    fun deleteThread(threadId: Long): Boolean =
        safe { resolver.delete(ContentUris.withAppendedId(Telephony.Threads.CONTENT_URI, threadId), null, null) > 0 } ?: false

    fun deleteMessage(message: Message): Boolean {
        val base = if (message.isMms) Mms.CONTENT_URI else Sms.CONTENT_URI
        return safe { resolver.delete(ContentUris.withAppendedId(base, message.id), null, null) > 0 } ?: false
    }

    fun smsUri(id: Long): Uri = ContentUris.withAppendedId(Sms.CONTENT_URI, id)

    private fun update(uri: Uri, values: ContentValues) {
        safe { resolver.update(uri, values, null, null) }
    }

    private fun threadIdOfSms(uri: Uri): Long? = safe {
        resolver.query(uri, arrayOf(Sms.THREAD_ID), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }
    }

    /** Sin permiso o sin ser app predeterminada el proveedor lanza SecurityException: se ignora. */
    private inline fun <T> safe(block: () -> T): T? =
        try { block() } catch (_: SecurityException) { null } catch (_: IllegalArgumentException) { null }

    companion object {
        /** Cualquier cambio de SMS o MMS se notifica bajo esta URI. */
        val CHANGES_URI: Uri = Uri.parse("content://mms-sms/")
        private val THREADS_URI: Uri = Uri.parse("content://mms-sms/conversations?simple=true")
        private val CANONICAL_URI: Uri = Uri.parse("content://mms-sms/canonical-addresses")
        private val MMS_PART_URI: Uri = Uri.parse("content://mms/part")
        private const val PDU_FROM = 137
    }
}
