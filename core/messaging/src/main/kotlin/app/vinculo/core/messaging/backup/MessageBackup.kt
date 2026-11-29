package app.vinculo.core.messaging.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import app.vinculo.core.messaging.telephony.MmsStore
import app.vinculo.core.messaging.telephony.TelephonyStore
import app.vinculo.core.model.BackupArchive
import app.vinculo.core.model.BackupCrypto
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Copia de seguridad opcional de SMS y MMS (con sus fotos, vídeos y archivos) en un archivo
 * cifrado que el usuario guarda donde quiera. Nada se sube a ningún servidor.
 *
 * Formato v2: [BackupArchive] (JSON + adjuntos) cifrado con [BackupCrypto].
 * Las copias v1 (solo JSON con SMS, hechas con Vínculo) se siguen pudiendo restaurar.
 * Para no agotar la memoria, los adjuntos se incluyen hasta [MAX_ATTACHMENT_BYTES];
 * los que no caben se omiten (el texto del MMS sí se guarda) y se informa de cuántos fueron.
 */
class MessageBackup(context: Context) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver
    private val telephony = TelephonyStore(app)
    private val mmsStore = MmsStore(app)

    /** Resultado de exportar: mensajes guardados y adjuntos omitidos por tamaño. */
    class ExportResult(val messages: Int, val omittedAttachments: Int)

    suspend fun export(out: OutputStream, password: CharArray): ExportResult = withContext(Dispatchers.IO) {
        val sms = exportSms()
        val blobs = ArrayList<ByteArray>()
        val (mms, omitted) = exportMms(blobs)
        val json = JSONObject()
            .put("version", 2)
            .put("creado", System.currentTimeMillis())
            .put("sms", sms)
            .put("mms", mms)
        out.write(BackupCrypto.encrypt(BackupArchive.write(json.toString(), blobs), password))
        ExportResult(sms.length() + mms.length(), omitted)
    }

    /** Restaura sin duplicar mensajes que ya existen. Requiere ser la app de SMS predeterminada. */
    suspend fun restore(input: InputStream, password: CharArray): Int = withContext(Dispatchers.IO) {
        val plain = BackupCrypto.decrypt(input.readBytes(), password)
        val (text, blobs) = if (BackupArchive.isArchive(plain)) {
            BackupArchive.read(plain).let { it.json to it.blobs }
        } else {
            String(plain, Charsets.UTF_8) to emptyList() // copia v1: solo SMS
        }
        val json = JSONObject(text)
        var restored = restoreSms(json.optJSONArray("sms") ?: JSONArray())
        json.optJSONArray("mms")?.let { restored += restoreMms(it, blobs) }
        restored
    }

    // ------------------------------------------------------------------ SMS

    private fun exportSms(): JSONArray {
        val items = JSONArray()
        resolver.query(
            Sms.CONTENT_URI,
            arrayOf(Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.DATE_SENT, Sms.TYPE, Sms.READ, Sms.SUBSCRIPTION_ID),
            null, null, "${Sms.DATE} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                items.put(
                    JSONObject()
                        .put("a", c.getString(0).orEmpty())
                        .put("b", c.getString(1).orEmpty())
                        .put("d", c.getLong(2))
                        .put("ds", c.getLong(3))
                        .put("t", c.getInt(4))
                        .put("r", c.getInt(5))
                        .put("s", if (c.isNull(6)) -1 else c.getInt(6)),
                )
            }
        }
        return items
    }

    private fun restoreSms(items: JSONArray): Int {
        val existing = HashSet<String>()
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms.ADDRESS, Sms.DATE, Sms.BODY), null, null, null)?.use { c ->
            while (c.moveToNext()) existing += smsKey(c.getString(0).orEmpty(), c.getLong(1), c.getString(2).orEmpty())
        }
        var restored = 0
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            val address = o.getString("a")
            val body = o.getString("b")
            val date = o.getLong("d")
            if (!existing.add(smsKey(address, date, body))) continue
            val values = ContentValues().apply {
                put(Sms.ADDRESS, address)
                put(Sms.BODY, body)
                put(Sms.DATE, date)
                put(Sms.DATE_SENT, o.optLong("ds", date))
                put(Sms.TYPE, o.optInt("t", Sms.MESSAGE_TYPE_INBOX))
                put(Sms.READ, 1)
                put(Sms.SEEN, 1)
                put(Sms.SUBSCRIPTION_ID, o.optInt("s", -1))
            }
            if (resolver.insert(Sms.CONTENT_URI, values) != null) restored++
        }
        return restored
    }

    private fun smsKey(address: String, date: Long, body: String) = "$address|$date|${body.hashCode()}"

    // ------------------------------------------------------------------ MMS

    private fun exportMms(blobs: MutableList<ByteArray>): Pair<JSONArray, Int> {
        val items = JSONArray()
        var omitted = 0
        var blobBytes = 0L
        val threadAddresses = HashMap<Long, List<String>>()
        resolver.query(
            Mms.CONTENT_URI,
            arrayOf(Mms._ID, Mms.THREAD_ID, Mms.DATE, Mms.DATE_SENT, Mms.MESSAGE_BOX, Mms.READ, Mms.SUBSCRIPTION_ID, Mms.SUBJECT),
            null, null, "${Mms.DATE} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val thread = c.getLong(1)
                val parts = JSONArray()
                resolver.query(PART_URI, arrayOf("_id", "ct", "text", "name", "cl", "cid"), "mid = ?", arrayOf(id.toString()), null)
                    ?.use { p ->
                        while (p.moveToNext()) {
                            val type = p.getString(1).orEmpty().lowercase()
                            val part = JSONObject().put("ct", type)
                            p.getString(3)?.let { part.put("n", it) }
                            p.getString(4)?.let { part.put("cl", it) }
                            p.getString(5)?.let { part.put("cid", it) }
                            if (type.startsWith("text/") || type == "application/smil") {
                                part.put("tx", p.getString(2).orEmpty())
                            } else {
                                val partUri = ContentUris.withAppendedId(PART_URI, p.getLong(0))
                                val data = runCatching { resolver.openInputStream(partUri)?.use { it.readBytes() } }.getOrNull()
                                if (data == null || blobBytes + data.size > MAX_ATTACHMENT_BYTES) {
                                    omitted++
                                    continue
                                }
                                part.put("bl", blobs.size)
                                blobs += data
                                blobBytes += data.size
                            }
                            parts.put(part)
                        }
                    }
                val addresses = JSONArray()
                resolver.query(Uri.parse("content://mms/$id/addr"), arrayOf(Mms.Addr.ADDRESS, Mms.Addr.TYPE), null, null, null)
                    ?.use { a ->
                        while (a.moveToNext()) {
                            val address = a.getString(0) ?: continue
                            addresses.put(JSONObject().put("a", address).put("t", a.getInt(1)))
                        }
                    }
                val thAddresses = threadAddresses.getOrPut(thread) { runCatching { telephony.addressesOf(thread) }.getOrDefault(emptyList()) }
                items.put(
                    JSONObject()
                        .put("d", c.getLong(2))
                        .put("ds", c.getLong(3))
                        .put("b", c.getInt(4))
                        .put("r", c.getInt(5))
                        .put("s", if (c.isNull(6)) -1 else c.getInt(6))
                        .apply { c.getString(7)?.let { put("su", it) } }
                        .put("th", JSONArray(thAddresses))
                        .put("ad", addresses)
                        .put("p", parts),
                )
            }
        }
        return items to omitted
    }

    private fun restoreMms(items: JSONArray, blobs: List<ByteArray>): Int {
        val existing = HashSet<String>()
        resolver.query(Mms.CONTENT_URI, arrayOf(Mms.DATE, Mms.MESSAGE_BOX), null, null, null)?.use { c ->
            while (c.moveToNext()) existing += "${c.getLong(0)}|${c.getInt(1)}"
        }
        var restored = 0
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            val date = o.getLong("d")
            val box = o.optInt("b", Mms.MESSAGE_BOX_INBOX)
            if (!existing.add("$date|$box")) continue
            val addresses = o.optJSONArray("ad") ?: JSONArray()
            val addressList = (0 until addresses.length()).map { addresses.getJSONObject(it) }
                .map { it.getString("a") to it.optInt("t", MmsStore.PDU_TO) }
            val th = o.optJSONArray("th") ?: JSONArray()
            val thread = (0 until th.length()).map { th.getString(it) }.filter(String::isNotBlank).toSet()
                .ifEmpty { addressList.map { it.first }.filter { it.isNotBlank() && it != "insert-address-token" }.toSet() }
            val partsJson = o.optJSONArray("p") ?: JSONArray()
            val parts = (0 until partsJson.length()).mapNotNull { index ->
                val p = partsJson.getJSONObject(index)
                val data = when {
                    p.has("tx") -> p.getString("tx").toByteArray(Charsets.UTF_8)
                    p.has("bl") -> blobs.getOrNull(p.getInt("bl"))
                    else -> null
                } ?: return@mapNotNull null
                MmsStore.RestoredPart(
                    contentType = p.optString("ct", "application/octet-stream"),
                    name = p.optString("n").takeIf(String::isNotBlank),
                    contentLocation = p.optString("cl").takeIf(String::isNotBlank),
                    contentId = p.optString("cid").takeIf(String::isNotBlank),
                    data = data,
                )
            }
            val ok = mmsStore.restore(
                threadAddresses = thread,
                date = date,
                dateSent = o.optLong("ds", date),
                box = box,
                read = o.optInt("r", 1) == 1,
                subscriptionId = o.optInt("s", -1),
                subject = o.optString("su").takeIf(String::isNotBlank),
                addresses = addressList,
                parts = parts,
            )
            if (ok) restored++
        }
        return restored
    }

    private companion object {
        val PART_URI: Uri = Uri.parse("content://mms/part")

        /** Límite de adjuntos por copia (la copia se construye en memoria antes de cifrarla). */
        const val MAX_ATTACHMENT_BYTES = 64L * 1024 * 1024
    }
}
