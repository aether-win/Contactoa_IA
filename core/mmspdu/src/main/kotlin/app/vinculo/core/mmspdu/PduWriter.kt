package app.vinculo.core.mmspdu

import java.io.ByteArrayOutputStream

/** Escribe los PDU que una app de mensajes envía: m-send-req y m-notifyresp-ind. */
object PduWriter {

    /** Adjunto a enviar. El primero de tipo texto se usa como cuerpo del mensaje. */
    class OutgoingPart(val contentType: String, val data: ByteArray, val fileName: String)

    /**
     * Construye un m-send-req multipart/related con una presentación SMIL generada.
     * @param recipients números o correos; "From" lo rellena el operador (insert-address-token).
     */
    fun sendRequest(
        recipients: List<String>,
        parts: List<OutgoingPart>,
        subject: String? = null,
        transactionId: String = newTransactionId(),
        requestDeliveryReport: Boolean = false,
        dateSeconds: Long = System.currentTimeMillis() / 1000,
    ): ByteArray {
        require(recipients.isNotEmpty()) { "Sin destinatarios" }
        require(parts.isNotEmpty()) { "Sin contenido" }
        val named = uniqueNames(parts)
        val smil = buildSmil(named)

        val w = Writer()
        w.field(WellKnown.MESSAGE_TYPE); w.u8(MessageType.SEND_REQ)
        w.field(WellKnown.TRANSACTION_ID); w.textString(transactionId)
        w.field(WellKnown.MMS_VERSION); w.u8(0x80 or MmsHeaders.VERSION_1_2)
        w.field(WellKnown.DATE); w.longInteger(dateSeconds)
        w.field(WellKnown.FROM); w.valueLength(1); w.u8(WellKnown.INSERT_ADDRESS)
        recipients.forEach { w.field(WellKnown.TO); w.encodedUtf8(formatAddress(it)) }
        if (!subject.isNullOrBlank()) { w.field(WellKnown.SUBJECT); w.encodedUtf8(subject) }
        w.field(WellKnown.MESSAGE_CLASS); w.u8(0x80) // personal
        w.field(WellKnown.PRIORITY); w.u8(0x81) // normal
        w.field(WellKnown.DELIVERY_REPORT); w.u8(if (requestDeliveryReport) WellKnown.YES else WellKnown.NO)
        w.field(WellKnown.READ_REPORT); w.u8(WellKnown.NO)

        // Content-Type: application/vnd.wap.multipart.related; type="application/smil"; start="<smil>"
        w.field(WellKnown.CONTENT_TYPE)
        w.withLength {
            it.u8(0x80 or WellKnown.contentTypeCode("application/vnd.wap.multipart.related")!!)
            it.u8(0x80 or WellKnown.PARAM_TYPE_MULTIPART); it.textString("application/smil")
            it.u8(0x80 or WellKnown.PARAM_START); it.textString("<smil>")
        }

        // Cuerpo: SMIL primero, luego cada parte.
        val all = listOf(Named("smil.xml", "smil", OutgoingPart("application/smil", smil.toByteArray(), "smil.xml"))) + named
        w.uintvar(all.size.toLong())
        all.forEach { n -> writePart(w, n) }
        return w.toByteArray()
    }

    /** Respuesta al aviso de MMS: "descargado" (o diferido/rechazado). */
    fun notifyResponse(transactionId: String, status: Int = NotifyStatus.RETRIEVED, reportAllowed: Boolean = false): ByteArray {
        val w = Writer()
        w.field(WellKnown.MESSAGE_TYPE); w.u8(MessageType.NOTIFY_RESP_IND)
        w.field(WellKnown.TRANSACTION_ID); w.textString(transactionId)
        w.field(WellKnown.MMS_VERSION); w.u8(0x80 or MmsHeaders.VERSION_1_2)
        w.field(WellKnown.STATUS); w.u8(status)
        w.field(WellKnown.REPORT_ALLOWED); w.u8(if (reportAllowed) WellKnown.YES else WellKnown.NO)
        return w.toByteArray()
    }

    fun newTransactionId(): String = "T" + java.lang.Long.toHexString(System.currentTimeMillis()) +
        java.lang.Long.toHexString((Math.random() * 0xFFFFFF).toLong())

    /** Teléfonos con "/TYPE=PLMN" sin separadores; correos tal cual. */
    internal fun formatAddress(address: String): String =
        if ('@' in address) address
        else address.filter { it.isDigit() || it == '+' || it == '*' || it == '#' } + "/TYPE=PLMN"

    // ------------------------------------------------------------------ partes y SMIL

    private class Named(val name: String, val cid: String, val part: OutgoingPart)

    private fun uniqueNames(parts: List<OutgoingPart>): List<Named> {
        val used = HashSet<String>()
        return parts.mapIndexed { i, p ->
            val base = p.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "parte$i" }
            var name = base
            var n = 1
            while (!used.add(name.lowercase())) name = "${n++}_$base"
            Named(name, "p$i", p)
        }
    }

    /** Presentación mínima: una diapositiva por parte, texto debajo de la imagen. */
    private fun buildSmil(parts: List<Named>): String = buildString {
        append("<smil><head><layout><root-layout/>")
        append("<region id=\"Image\" fit=\"meet\" top=\"0\" left=\"0\" height=\"80%\" width=\"100%\"/>")
        append("<region id=\"Text\" top=\"80%\" left=\"0\" height=\"20%\" width=\"100%\"/>")
        append("</layout></head><body>")
        parts.forEach { n ->
            val type = n.part.contentType
            val tag = when {
                type.startsWith("image/") -> "img"
                type.startsWith("video/") -> "video"
                type.startsWith("audio/") -> "audio"
                type.startsWith("text/") -> "text"
                else -> "ref"
            }
            val region = if (tag == "text") " region=\"Text\"" else if (tag == "img" || tag == "video") " region=\"Image\"" else ""
            append("<par dur=\"5000ms\"><$tag src=\"${n.name}\"$region/></par>")
        }
        append("</body></smil>")
    }

    private fun writePart(w: Writer, n: Named) {
        val headers = Writer()
        val type = n.part.contentType.lowercase()
        val code = WellKnown.contentTypeCode(type)
        val isText = type.startsWith("text/") || type == "application/smil"
        // Content-Type de la parte (con charset UTF‑8 y nombre).
        headers.withLength {
            if (code != null) it.u8(0x80 or code) else it.textString(type)
            if (isText) { it.u8(0x80 or WellKnown.PARAM_CHARSET); it.u8(0x80 or Charsets.UTF8_MIB) }
            it.u8(0x80 or WellKnown.PARAM_NAME); it.textString(n.name)
        }
        headers.u8(0x80 or WellKnown.PART_CONTENT_ID); headers.quotedString("<${n.cid}>")
        headers.u8(0x80 or WellKnown.PART_CONTENT_LOCATION); headers.textString(n.name)

        val headerBytes = headers.toByteArray()
        w.uintvar(headerBytes.size.toLong())
        w.uintvar(n.part.data.size.toLong())
        w.bytes(headerBytes)
        w.bytes(n.part.data)
    }

    // ------------------------------------------------------------------ escritor de bytes

    internal class Writer {
        private val out = ByteArrayOutputStream()

        fun u8(b: Int) = out.write(b and 0xFF)
        fun bytes(b: ByteArray) = out.write(b, 0, b.size)
        fun field(code: Int) = u8(0x80 or code)
        fun toByteArray(): ByteArray = out.toByteArray()

        fun uintvar(value: Long) {
            var v = value
            val stack = ArrayList<Int>()
            stack += (v and 0x7F).toInt()
            v = v ushr 7
            while (v > 0) {
                stack += ((v and 0x7F) or 0x80).toInt()
                v = v ushr 7
            }
            stack.asReversed().forEach(::u8)
        }

        fun valueLength(length: Int) {
            if (length < 31) u8(length) else { u8(31); uintvar(length.toLong()) }
        }

        fun longInteger(value: Long) {
            var v = value
            val bytes = ArrayList<Int>()
            do { bytes += (v and 0xFF).toInt(); v = v ushr 8 } while (v > 0)
            u8(bytes.size)
            bytes.asReversed().forEach(::u8)
        }

        fun textString(text: String) {
            val b = text.toByteArray(kotlin.text.Charsets.UTF_8)
            if (b.isNotEmpty() && (b[0].toInt() and 0xFF) >= 0x80) u8(0x7F)
            bytes(b); u8(0)
        }

        fun quotedString(text: String) { u8(0x22); bytes(text.toByteArray(kotlin.text.Charsets.UTF_8)); u8(0) }

        /** Encoded-string con charset UTF‑8 explícito (admite tildes y emojis). */
        fun encodedUtf8(text: String) {
            val inner = Writer()
            inner.u8(0x80 or Charsets.UTF8_MIB)
            inner.textString(text)
            val b = inner.toByteArray()
            valueLength(b.size)
            bytes(b)
        }

        /** Escribe Value-length + contenido construido en [block]. */
        fun withLength(block: (Writer) -> Unit) {
            val inner = Writer()
            block(inner)
            val b = inner.toByteArray()
            valueLength(b.size)
            bytes(b)
        }
    }
}
