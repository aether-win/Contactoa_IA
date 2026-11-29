package app.vinculo.core.data

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Contacto encontrado para un número de teléfono. */
data class ContactMatch(
    val contactId: Long,
    val lookupKey: String,
    val name: String,
    val photoThumbUri: String?,
)

/**
 * Identifica números de teléfono con la agenda del sistema (ContactsContract.PhoneLookup).
 * Es la única fuente de nombres y fotos para la mensajería: no hay agenda duplicada.
 * Los resultados se guardan en caché y la caché se vacía cuando cambian los contactos.
 */
class PhoneLookup private constructor(context: Context) {
    private val resolver = context.applicationContext.contentResolver
    private val cache = ConcurrentHashMap<String, Result>()

    private sealed interface Result {
        data class Found(val match: ContactMatch) : Result
        data object Missing : Result
    }

    init {
        runCatching {
            resolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI, true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) = cache.clear()
                },
            )
        }
    }

    suspend fun find(number: String): ContactMatch? = withContext(Dispatchers.IO) { findBlocking(number) }

    /** Versión bloqueante para receptores que ya están en un hilo de fondo. */
    fun findBlocking(number: String): ContactMatch? {
        val key = number.trim()
        if (key.isEmpty()) return null
        cache[key]?.let { return (it as? Result.Found)?.match }

        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(key))
        val projection = arrayOf(
            ContactsContract.PhoneLookup._ID,
            ContactsContract.PhoneLookup.LOOKUP_KEY,
            ContactsContract.PhoneLookup.DISPLAY_NAME,
            ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI,
        )
        val match = try {
            resolver.query(uri, projection, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    ContactMatch(
                        contactId = c.getLong(0),
                        lookupKey = c.getString(1).orEmpty(),
                        name = c.getString(2).orEmpty().ifBlank { key },
                        photoThumbUri = c.getString(3),
                    )
                } else null
            }
        } catch (_: SecurityException) {
            return null // sin permiso de contactos: no se guarda en caché
        } catch (_: IllegalArgumentException) {
            null // números con formato que el proveedor rechaza (p. ej. códigos cortos raros)
        }
        cache[key] = match?.let(Result::Found) ?: Result.Missing
        return match
    }

    companion object {
        @Volatile private var instance: PhoneLookup? = null

        fun get(context: Context): PhoneLookup =
            instance ?: synchronized(this) {
                instance ?: PhoneLookup(context).also { instance = it }
            }
    }
}
