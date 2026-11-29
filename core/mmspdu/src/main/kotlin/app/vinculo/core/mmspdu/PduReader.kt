package app.vinculo.core.mmspdu

/**
 * Lee PDU de MMS: m-notification-ind, m-retrieve-conf, m-send-conf, m-delivery-ind…
 * Tolerante: las cabeceras desconocidas se saltan según las reglas genéricas de WSP.
 * Seguro ante datos malformados: toda longitud se comprueba contra los bytes restantes,
 * de modo que la lectura siempre avanza, termina y solo falla con [PduException].
 */
object PduReader {

    fun read(bytes: ByteArray): MmsPdu {
        val r = Reader(bytes)
        val headers = readHeaders(r)
        val type = headers.contentType?.mimeType?.lowercase().orEmpty()
        val parts = when {
            headers.contentType == null -> emptyList()
            type.startsWith("application/vnd.wap.multipart") || type.startsWith("multipart/") -> readMultipart(r)
            // Cuerpo de una sola parte (poco común): se devuelve tal cual.
            r.remaining > 0 -> listOf(
                PduPart(type, r.bytes(r.remaining), headers.contentType.charset),
            )
            else -> emptyList()
        }
        return MmsPdu(headers, parts)
    }

    // ------------------------------------------------------------------ cabeceras

    private fun readHeaders(r: Reader): MmsHeaders {
        var h = MmsHeaders(messageType = -1)
        while (r.remaining > 0) {
            val field = r.u8()
            if (field and 0x80 == 0) {
                // Cabecera textual (application-header): nombre\0 valor\0. Se ignora.
                r.pos--
                r.textString(); r.textString()
                continue
            }
            when (field and 0x7F) {
                WellKnown.MESSAGE_TYPE -> h = h.copy(messageType = r.u8())
                WellKnown.TRANSACTION_ID -> h = h.copy(transactionId = r.textString())
                WellKnown.MMS_VERSION -> h = h.copy(version = r.u8() and 0x7F)
                WellKnown.MESSAGE_ID -> h = h.copy(messageId = r.textString())
                WellKnown.DATE -> h = h.copy(date = r.longInteger())
                WellKnown.FROM -> h = h.copy(from = readFrom(r))
                WellKnown.TO -> h = h.copy(to = h.to + r.encodedString())
                WellKnown.CC -> h = h.copy(cc = h.cc + r.encodedString())
                WellKnown.BCC -> h = h.copy(bcc = h.bcc + r.encodedString())
                WellKnown.SUBJECT -> h = h.copy(subject = r.encodedString())
                WellKnown.CONTENT_LOCATION -> h = h.copy(contentLocation = r.textString())
                WellKnown.MESSAGE_SIZE -> h = h.copy(messageSize = r.longInteger())
                WellKnown.EXPIRY -> h = h.copy(expiry = readTimeValue(r))
                WellKnown.DELIVERY_TIME -> readTimeValue(r)
                WellKnown.MESSAGE_CLASS -> h = h.copy(messageClass = readMessageClass(r))
                WellKnown.PRIORITY -> h = h.copy(priority = r.u8())
                WellKnown.DELIVERY_REPORT -> h = h.copy(deliveryReport = r.u8() == WellKnown.YES)
                WellKnown.READ_REPORT -> h = h.copy(readReport = r.u8() == WellKnown.YES)
                WellKnown.RESPONSE_STATUS -> h = h.copy(responseStatus = r.u8())
                WellKnown.RETRIEVE_STATUS -> h = h.copy(retrieveStatus = r.u8())
                WellKnown.STATUS -> h = h.copy(status = r.u8())
                WellKnown.CONTENT_TYPE -> {
                    // Content-Type es siempre la última cabecera: lo que sigue es el cuerpo.
                    if (h.messageType < 0) throw PduException("PDU sin X-Mms-Message-Type")
                    return h.copy(contentType = readContentType(r))
                }
                else -> r.skipValue()
            }
        }
        if (h.messageType < 0) throw PduException("PDU sin X-Mms-Message-Type")
        return h
    }

    private fun readFrom(r: Reader): String? {
        val length = r.valueLength()
        val end = r.pos + length
        val token = r.u8()
        val address = if (token == WellKnown.ADDRESS_PRESENT && r.pos < end) r.encodedString() else null
        r.pos = end
        return address?.let(::cleanAddress)
    }

    private fun readTimeValue(r: Reader): Long {
        val length = r.valueLength()
        val end = r.pos + length
        val kind = r.u8()
        val value = r.longInteger()
        r.pos = end
        // Las fechas relativas se devuelven en segundos desde ahora (negativo = absoluta marcada).
        return if (kind == WellKnown.ABSOLUTE) value else System.currentTimeMillis() / 1000 + value
    }

    private fun readMessageClass(r: Reader): String {
        val b = r.peek()
        return if (b >= 0x80) {
            r.u8()
            when (b) { 0x80 -> "personal"; 0x81 -> "advertisement"; 0x82 -> "informational"; 0x83 -> "auto"; else -> "personal" }
        } else r.textString()
    }

    /** "+50499998888/TYPE=PLMN" → "+50499998888". */
    private fun cleanAddress(raw: String): String = raw.substringBefore("/TYPE=", raw).trim()

    internal fun readContentType(r: Reader): ContentType {
        val first = r.peek()
        return when {
            first >= 0x80 -> ContentType(WellKnown.contentTypes.getOrElse(r.u8() and 0x7F) { "application/octet-stream" })
            first in 0x20..0x7F -> ContentType(r.textString())
            else -> {
                val length = r.valueLength()
                val end = r.pos + length
                val media = if (r.peek() >= 0x80) {
                    WellKnown.contentTypes.getOrElse(r.u8() and 0x7F) { "application/octet-stream" }
                } else if (r.peek() in 0x20..0x7F) {
                    r.textString()
                } else {
                    // Integer-value con código largo: poco común, se trata como binario.
                    r.integerValue().let { "application/octet-stream" }
                }
                ContentType(media, readParams(r, end))
            }
        }
    }

    private fun readParams(r: Reader, end: Int): Map<String, String> {
        val params = LinkedHashMap<String, String>()
        while (r.pos < end) {
            val b = r.peek()
            if (b >= 0x80) {
                val code = r.u8() and 0x7F
                val name = WellKnown.paramNames[code] ?: "p$code"
                val value = when (code) {
                    WellKnown.PARAM_CHARSET -> {
                        if (r.peek() == 0x80) { r.u8(); "0" } else r.integerValue().toString()
                    }
                    WellKnown.PARAM_TYPE_MULTIPART, 0x03 -> {
                        if (r.peek() >= 0x80) WellKnown.contentTypes.getOrElse(r.u8() and 0x7F) { "" } else r.textOrNoValue()
                    }
                    0x00 -> { r.uintvar(); "" }
                    0x16, 0x0E -> r.integerValue().toString()
                    else -> r.textOrNoValue()
                }
                params[name] = value
            } else if (b in 0x20..0x7F) {
                val name = r.textString().lowercase()
                val value = if (r.peek() < 0x20 || r.peek() >= 0x80) r.integerValue().toString() else r.textOrNoValue()
                params[name] = value
            } else {
                break // datos inesperados: se deja de leer parámetros
            }
        }
        r.pos = end
        return params
    }

    // ------------------------------------------------------------------ cuerpo multipart

    private fun readMultipart(r: Reader): List<PduPart> {
        if (r.remaining == 0) return emptyList()
        val count = r.uintvarInt()
        // Sin reservar memoria según el recuento declarado: un valor enorme no debe agotarla.
        val parts = ArrayList<PduPart>()
        repeat(count) {
            if (r.remaining <= 0) return parts
            val headersLength = r.uintvarInt()
            val dataLength = r.uintvarInt()
            if (headersLength > r.remaining) throw PduException("Cabeceras de parte fuera de rango")
            val headersEnd = r.pos + headersLength
            val type = readContentType(r)
            var contentId: String? = null
            var location: String? = null
            var name: String? = type.params["name"] ?: type.params["filename"]
            while (r.pos < headersEnd) {
                val field = r.peek()
                if (field >= 0x80) {
                    when (r.u8() and 0x7F) {
                        WellKnown.PART_CONTENT_ID -> contentId = r.quotedOrText()
                        WellKnown.PART_CONTENT_LOCATION -> location = r.textString()
                        WellKnown.PART_CONTENT_DISPOSITION, WellKnown.PART_CONTENT_DISPOSITION_14 -> {
                            val length = r.valueLength()
                            val dispEnd = r.pos + length
                            if (r.pos < dispEnd) r.u8().let { d -> if (d < 0x80) { r.pos--; r.textString() } }
                            val p = readParams(r, dispEnd)
                            name = name ?: p["filename"] ?: p["name"]
                        }
                        else -> r.skipValue()
                    }
                } else {
                    // Cabecera textual: nombre\0 valor\0
                    val header = r.textString().lowercase()
                    val value = r.textString()
                    when (header) {
                        "content-id" -> contentId = value
                        "content-location" -> location = value
                    }
                }
            }
            if (r.pos > headersEnd) throw PduException("Cabeceras de parte mal formadas")
            r.pos = headersEnd
            // Datos truncados: se rechaza el PDU (el MMS queda pendiente y puede volver a descargarse).
            val data = r.bytes(dataLength)
            parts += PduPart(
                contentType = type.mimeType.lowercase(),
                data = data,
                charset = type.charset,
                name = name,
                contentId = contentId,
                contentLocation = location,
            )
        }
        return parts
    }

    // ------------------------------------------------------------------ lector de bytes

    internal class Reader(private val data: ByteArray) {
        var pos = 0
        val remaining: Int get() = data.size - pos

        fun peek(): Int = if (pos < data.size) data[pos].toInt() and 0xFF else throw PduException("Fin inesperado")
        fun u8(): Int = peek().also { pos++ }

        fun bytes(n: Int): ByteArray {
            if (n < 0 || pos + n > data.size) throw PduException("Longitud fuera de rango")
            return data.copyOfRange(pos, pos + n).also { pos += n }
        }

        fun uintvar(): Long {
            var value = 0L
            repeat(5) {
                val b = u8()
                value = (value shl 7) or (b and 0x7F).toLong()
                if (b and 0x80 == 0) return value
            }
            throw PduException("uintvar demasiado largo")
        }

        /** uintvar que debe caber en un Int no negativo (longitudes y recuentos). */
        fun uintvarInt(): Int {
            val v = uintvar()
            if (v > Int.MAX_VALUE) throw PduException("Longitud demasiado grande")
            return v.toInt()
        }

        /** Avanza [n] bytes comprobando que existan. */
        fun skip(n: Int) {
            if (n < 0 || n > remaining) throw PduException("Longitud fuera de rango")
            pos += n
        }

        /** Value-length: 0–30 directo; 31 seguido de uintvar. Nunca mayor que lo que queda. */
        fun valueLength(): Int {
            val b = u8()
            val length = when {
                b < 31 -> b
                b == 31 -> uintvarInt()
                else -> throw PduException("Value-length inválido")
            }
            if (length > remaining) throw PduException("Value-length fuera de rango")
            return length
        }

        fun longInteger(): Long {
            val length = u8()
            if (length > 8) throw PduException("Long-integer demasiado largo")
            var v = 0L
            repeat(length) { v = (v shl 8) or u8().toLong() }
            return v
        }

        /** Short-integer (bit alto) o Long-integer. */
        fun integerValue(): Long {
            val b = peek()
            return if (b >= 0x80) (u8() and 0x7F).toLong() else longInteger()
        }

        fun textString(): String {
            if (peek() == 0x7F) u8() // comilla de texto que empieza por un byte alto
            val start = pos
            while (pos < data.size && data[pos].toInt() != 0) pos++
            val s = String(data, start, pos - start, kotlin.text.Charsets.UTF_8)
            if (pos < data.size) pos++ // fin \0
            return s
        }

        fun quotedOrText(): String {
            if (peek() == 0x22) u8()
            return textString()
        }

        fun textOrNoValue(): String {
            if (peek() == 0x00) { u8(); return "" }
            return quotedOrText()
        }

        /** Encoded-string-value: texto simple o (longitud, charset, texto). */
        fun encodedString(): String {
            val b = peek()
            if (b >= 0x20) return textString()
            val length = valueLength()
            val end = pos + length
            val charset = integerValue().toInt()
            if (pos < end && peek() == 0x7F) u8()
            var textEnd = end
            if (textEnd > pos && data[textEnd - 1].toInt() == 0) textEnd--
            val text = String(data, pos, (textEnd - pos).coerceAtLeast(0), Charsets.forMib(charset))
            pos = end
            return text
        }

        /** Salta un valor de cabecera desconocida según las reglas generales de WSP. */
        fun skipValue() {
            val b = peek()
            when {
                b < 31 -> { u8(); skip(b) }
                b == 31 -> { u8(); skip(uintvarInt()) }
                b < 128 -> textString()
                else -> u8()
            }
        }
    }

    /** Une textos de varias partes (útil para la vista previa). */
    fun joinText(parts: List<PduPart>): String =
        parts.filter { it.contentType == "text/plain" }.joinToString("\n") { it.text() }
}
