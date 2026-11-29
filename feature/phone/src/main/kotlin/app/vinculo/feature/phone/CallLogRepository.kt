package app.vinculo.feature.phone

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import app.vinculo.core.data.PhoneLookup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest

enum class CallType { Incoming, Outgoing, Missed, Rejected, Blocked, Voicemail }

data class CallEntry(
    val id: Long,
    val number: String,
    val name: String?,
    val contactId: Long?,
    val photoUri: String?,
    val type: CallType,
    val date: Long,
    val durationSeconds: Long,
    /** Llamadas seguidas del mismo número y tipo, agrupadas. */
    val count: Int = 1,
)

/** Registro de llamadas del sistema, identificado con la agenda (sin copia propia). */
class CallLogRepository(private val resolver: ContentResolver, private val lookup: PhoneLookup) {

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(limit: Int = 300): Flow<List<CallEntry>> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        trySend(Unit)
        runCatching { resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer) }
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate().mapLatest { load(limit) }.flowOn(Dispatchers.IO)

    private fun load(limit: Int): List<CallEntry> {
        val raw = ArrayList<CallEntry>()
        try {
            resolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                // Sin "LIMIT" en el orden: algunos proveedores lo rechazan (IllegalArgumentException).
                // El límite se aplica al recorrer el cursor.
                null, null, "${CallLog.Calls.DATE} DESC",
            )?.use { c ->
                while (raw.size < limit && c.moveToNext()) {
                    val number = c.getString(1).orEmpty()
                    val match = if (number.isNotBlank()) lookup.findBlocking(number) else null
                    raw += CallEntry(
                        id = c.getLong(0),
                        number = number,
                        name = match?.name,
                        contactId = match?.contactId,
                        photoUri = match?.photoThumbUri,
                        type = when (c.getInt(2)) {
                            CallLog.Calls.INCOMING_TYPE -> CallType.Incoming
                            CallLog.Calls.OUTGOING_TYPE -> CallType.Outgoing
                            CallLog.Calls.MISSED_TYPE -> CallType.Missed
                            CallLog.Calls.REJECTED_TYPE -> CallType.Rejected
                            CallLog.Calls.BLOCKED_TYPE -> CallType.Blocked
                            CallLog.Calls.VOICEMAIL_TYPE -> CallType.Voicemail
                            else -> CallType.Incoming
                        },
                        date = c.getLong(3),
                        durationSeconds = c.getLong(4),
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: IllegalArgumentException) {
            return emptyList()
        }
        // Agrupa llamadas consecutivas iguales (mismo número y tipo).
        val grouped = ArrayList<CallEntry>()
        raw.forEach { e ->
            val last = grouped.lastOrNull()
            if (last != null && last.number == e.number && last.type == e.type) {
                grouped[grouped.lastIndex] = last.copy(count = last.count + 1)
            } else grouped += e
        }
        return grouped
    }
}
