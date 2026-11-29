package app.vinculo.core.mmspdu

/**
 * Formato binario de MMS (OMA MMS Encapsulation 1.2/1.3 sobre codificación WSP).
 * Implementación propia de Vínculo, escrita a partir de las especificaciones públicas.
 */
object MessageType {
    const val SEND_REQ = 0x80
    const val SEND_CONF = 0x81
    const val NOTIFICATION_IND = 0x82
    const val NOTIFY_RESP_IND = 0x83
    const val RETRIEVE_CONF = 0x84
    const val ACKNOWLEDGE_IND = 0x85
    const val DELIVERY_IND = 0x86
    const val READ_REC_IND = 0x87
    const val READ_ORIG_IND = 0x88
}

/** Valores de X-Mms-Status en m-notifyresp-ind. */
object NotifyStatus {
    const val EXPIRED = 0x80
    const val RETRIEVED = 0x81
    const val REJECTED = 0x82
    const val DEFERRED = 0x83
    const val UNRECOGNISED = 0x84
}

/** Content-Type con sus parámetros (claves en minúsculas: "charset", "type", "start", "name"...). */
data class ContentType(val mimeType: String, val params: Map<String, String> = emptyMap()) {
    val charset: Int? get() = params["charset"]?.toIntOrNull()
}

/** Una parte del cuerpo multipart: texto, imagen, vídeo, SMIL... */
class PduPart(
    val contentType: String,
    val data: ByteArray,
    val charset: Int? = null,
    val name: String? = null,
    val contentId: String? = null,
    val contentLocation: String? = null,
) {
    /** Texto decodificado según su juego de caracteres (UTF‑8 si no se indica). */
    fun text(): String = String(data, Charsets.forMib(charset ?: Charsets.UTF8_MIB))

    /** Nombre de archivo útil: name, Content-Location o Content-ID. */
    val fileName: String? get() = name ?: contentLocation ?: contentId?.trim('<', '>')
}

/** Cabeceras de un PDU. Solo se rellenan las que el tipo de mensaje usa. */
data class MmsHeaders(
    val messageType: Int,
    val transactionId: String? = null,
    val version: Int = VERSION_1_2,
    val messageId: String? = null,
    val date: Long? = null,
    val from: String? = null,
    val to: List<String> = emptyList(),
    val cc: List<String> = emptyList(),
    val bcc: List<String> = emptyList(),
    val subject: String? = null,
    val contentLocation: String? = null,
    val messageSize: Long? = null,
    val expiry: Long? = null,
    val messageClass: String? = null,
    val priority: Int? = null,
    val deliveryReport: Boolean? = null,
    val readReport: Boolean? = null,
    val responseStatus: Int? = null,
    val retrieveStatus: Int? = null,
    val status: Int? = null,
    val contentType: ContentType? = null,
) {
    companion object {
        /** Versión MMS 1.2 codificada (mayor << 4 | menor). */
        const val VERSION_1_2 = 0x12
    }
}

class MmsPdu(val headers: MmsHeaders, val parts: List<PduPart> = emptyList())

class PduException(message: String) : Exception(message)

/** Juegos de caracteres por su número IANA (MIBenum), como los usa WSP. */
object Charsets {
    const val UTF8_MIB = 106
    private val byMib = mapOf(
        3 to "US-ASCII", 4 to "ISO-8859-1", 5 to "ISO-8859-2", 6 to "ISO-8859-3", 7 to "ISO-8859-4",
        8 to "ISO-8859-5", 9 to "ISO-8859-6", 10 to "ISO-8859-7", 11 to "ISO-8859-8", 12 to "ISO-8859-9",
        17 to "Shift_JIS", 36 to "EUC-KR", 39 to "ISO-2022-JP", 106 to "UTF-8", 113 to "GBK",
        1000 to "UTF-16BE", 1013 to "UTF-16BE", 1014 to "UTF-16LE", 1015 to "UTF-16",
        2025 to "GB2312", 2026 to "Big5", 2252 to "windows-1252",
    )

    fun forMib(mib: Int): java.nio.charset.Charset =
        byMib[mib]?.let { runCatching { java.nio.charset.Charset.forName(it) }.getOrNull() } ?: kotlin.text.Charsets.UTF_8
}
