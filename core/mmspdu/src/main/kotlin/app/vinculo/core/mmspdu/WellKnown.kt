package app.vinculo.core.mmspdu

/** Tablas de números asignados públicas de WSP (WAP-230) y OMA MMS Encapsulation. */
internal object WellKnown {

    // Campos de cabecera MMS (sin el bit alto).
    const val BCC = 0x01
    const val CC = 0x02
    const val CONTENT_LOCATION = 0x03
    const val CONTENT_TYPE = 0x04
    const val DATE = 0x05
    const val DELIVERY_REPORT = 0x06
    const val DELIVERY_TIME = 0x07
    const val EXPIRY = 0x08
    const val FROM = 0x09
    const val MESSAGE_CLASS = 0x0A
    const val MESSAGE_ID = 0x0B
    const val MESSAGE_TYPE = 0x0C
    const val MMS_VERSION = 0x0D
    const val MESSAGE_SIZE = 0x0E
    const val PRIORITY = 0x0F
    const val READ_REPORT = 0x10
    const val REPORT_ALLOWED = 0x11
    const val RESPONSE_STATUS = 0x12
    const val RESPONSE_TEXT = 0x13
    const val STATUS = 0x15
    const val SUBJECT = 0x16
    const val TO = 0x17
    const val TRANSACTION_ID = 0x18
    const val RETRIEVE_STATUS = 0x19

    // Cabeceras WSP de cada parte.
    const val PART_CONTENT_LOCATION = 0x0E
    const val PART_CONTENT_ID = 0x40
    const val PART_CONTENT_DISPOSITION = 0x2E
    const val PART_CONTENT_DISPOSITION_14 = 0x45

    const val YES = 0x80
    const val NO = 0x81
    const val ADDRESS_PRESENT = 0x80
    const val INSERT_ADDRESS = 0x81
    const val ABSOLUTE = 0x80

    /** Tipos de contenido conocidos de WSP, por índice. */
    val contentTypes: List<String> = listOf(
        "*/*", "text/*", "text/html", "text/plain", "text/x-hdml", "text/x-ttml", "text/x-vCalendar",
        "text/x-vCard", "text/vnd.wap.wml", "text/vnd.wap.wmlscript", "text/vnd.wap.wta-event", "multipart/*",
        "multipart/mixed", "multipart/form-data", "multipart/byterantes", "multipart/alternative", "application/*",
        "application/java-vm", "application/x-www-form-urlencoded", "application/x-hdmlc",
        "application/vnd.wap.wmlc", "application/vnd.wap.wmlscriptc", "application/vnd.wap.wta-eventc",
        "application/vnd.wap.uaprof", "application/vnd.wap.wtls-ca-certificate",
        "application/vnd.wap.wtls-user-certificate", "application/x-x509-ca-cert", "application/x-x509-user-cert",
        "image/*", "image/gif", "image/jpeg", "image/tiff", "image/png", "image/vnd.wap.wbmp",
        "application/vnd.wap.multipart.*", "application/vnd.wap.multipart.mixed",
        "application/vnd.wap.multipart.form-data", "application/vnd.wap.multipart.byteranges",
        "application/vnd.wap.multipart.alternative", "application/xml", "text/xml", "application/vnd.wap.wbxml",
        "application/x-x968-cross-cert", "application/x-x968-ca-cert", "application/x-x968-user-cert",
        "text/vnd.wap.si", "application/vnd.wap.sic", "text/vnd.wap.sl", "application/vnd.wap.slc",
        "text/vnd.wap.co", "application/vnd.wap.coc", "application/vnd.wap.multipart.related",
        "application/vnd.wap.sia", "text/vnd.wap.connectivity-xml", "application/vnd.wap.connectivity-wbxml",
        "application/pkcs7-mime", "application/vnd.wap.hashed-certificate", "application/vnd.wap.signed-certificate",
        "application/vnd.wap.cert-response", "application/xhtml+xml", "application/wml+xml", "text/css",
        "application/vnd.wap.mms-message", "application/vnd.wap.rollover-certificate",
        "application/vnd.wap.locc+wbxml", "application/vnd.wap.loc+xml", "application/vnd.syncml.dm+wbxml",
        "application/vnd.syncml.dm+xml", "application/vnd.syncml.notification", "application/vnd.wap.xhtml+xml",
        "application/vnd.wv.csp.cir", "application/vnd.oma.dd+xml", "application/vnd.oma.drm.message",
        "application/vnd.oma.drm.content", "application/vnd.oma.drm.rights+xml",
        "application/vnd.oma.drm.rights+wbxml",
    )

    private val contentTypeIndex: Map<String, Int> =
        contentTypes.withIndex().associate { (i, t) -> t.lowercase() to i }

    fun contentTypeCode(mime: String): Int? = contentTypeIndex[mime.lowercase()]

    /** Nombres de los parámetros tipados de Content-Type (WSP 1.1–1.4). */
    val paramNames: Map<Int, String> = mapOf(
        0x00 to "q", 0x01 to "charset", 0x02 to "level", 0x03 to "type", 0x05 to "name", 0x06 to "filename",
        0x07 to "differences", 0x08 to "padding", 0x09 to "type", 0x0A to "start", 0x0B to "start-info",
        0x0C to "comment", 0x0D to "domain", 0x0E to "max-age", 0x0F to "path", 0x10 to "secure",
        0x16 to "size", 0x17 to "name", 0x18 to "filename", 0x19 to "start", 0x1A to "start-info",
        0x1B to "comment", 0x1C to "domain", 0x1D to "path",
    )

    const val PARAM_CHARSET = 0x01
    const val PARAM_NAME = 0x05
    const val PARAM_TYPE_MULTIPART = 0x09
    const val PARAM_START = 0x0A
}
