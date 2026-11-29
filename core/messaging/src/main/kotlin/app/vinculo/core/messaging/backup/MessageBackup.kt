package app.vinculo.core.messaging.backup

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony.Sms
import app.vinculo.core.model.BackupCrypto
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Copia de seguridad opcional de los SMS en un archivo cifrado que el usuario guarda donde
 * quiera (selector de archivos del sistema). Nada se sube a ningún servidor.
 * Los adjuntos de MMS no se incluyen.
 */
class MessageBackup(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    suspend fun export(out: OutputStream, password: CharArray): Int = withContext(Dispatchers.IO) {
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
        val json = JSONObject().put("version", 1).put("creado", System.currentTimeMillis()).put("sms", items)
        out.write(BackupCrypto.encrypt(json.toString().toByteArray(), password))
        items.length()
    }

    /** Restaura sin duplicar mensajes que ya existen. Requiere ser la app de SMS predeterminada. */
    suspend fun restore(input: InputStream, password: CharArray): Int = withContext(Dispatchers.IO) {
        val json = JSONObject(String(BackupCrypto.decrypt(input.readBytes(), password)))
        val items = json.getJSONArray("sms")
        val existing = HashSet<String>()
        resolver.query(Sms.CONTENT_URI, arrayOf(Sms.ADDRESS, Sms.DATE, Sms.BODY), null, null, null)?.use { c ->
            while (c.moveToNext()) existing += key(c.getString(0).orEmpty(), c.getLong(1), c.getString(2).orEmpty())
        }
        var restored = 0
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            val address = o.getString("a")
            val body = o.getString("b")
            val date = o.getLong("d")
            if (!existing.add(key(address, date, body))) continue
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
        restored
    }

    private fun key(address: String, date: Long, body: String) = "$address|$date|${body.hashCode()}"
}
