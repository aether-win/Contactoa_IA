package app.vinculo.core.mmspdu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class PduTest {

    @Test fun sendReqIdaYVuelta() {
        val image = ByteArray(5000) { (it % 251).toByte() }
        val bytes = PduWriter.sendRequest(
            recipients = listOf("+504 9988-7766", "ana@ejemplo.hn"),
            parts = listOf(
                PduWriter.OutgoingPart("image/jpeg", image, "foto playa.jpg"),
                PduWriter.OutgoingPart("text/plain", "¡Hola! ñandú 😀".toByteArray(), "texto.txt"),
            ),
            subject = "Vacaciones en Roatán",
            transactionId = "T123",
        )
        val pdu = PduReader.read(bytes)
        assertEquals(MessageType.SEND_REQ, pdu.headers.messageType)
        assertEquals("T123", pdu.headers.transactionId)
        assertEquals(listOf("+50499887766", "ana@ejemplo.hn"), pdu.headers.to.map { it.substringBefore("/TYPE") })
        assertEquals("Vacaciones en Roatán", pdu.headers.subject)
        assertEquals("application/vnd.wap.multipart.related", pdu.headers.contentType?.mimeType)
        assertEquals("<smil>", pdu.headers.contentType?.params?.get("start"))
        assertEquals("application/smil", pdu.headers.contentType?.params?.get("type"))
        assertEquals(3, pdu.parts.size)
        assertEquals("application/smil", pdu.parts[0].contentType)
        assertTrue(pdu.parts[0].text().contains("foto_playa.jpg"))
        assertEquals("image/jpeg", pdu.parts[1].contentType)
        assertArrayEquals(image, pdu.parts[1].data)
        assertEquals("foto_playa.jpg", pdu.parts[1].fileName)
        assertEquals("<p0>", pdu.parts[1].contentId)
        assertEquals("¡Hola! ñandú 😀", pdu.parts[2].text())
        assertEquals(106, pdu.parts[2].charset)
    }

    @Test fun notificacionDelOperador() {
        // m-notification-ind construido a mano según la especificación.
        val o = ByteArrayOutputStream()
        fun b(vararg v: Int) = v.forEach { o.write(it) }
        fun t(s: String) { o.write(s.toByteArray()); o.write(0) }
        b(0x8C, 0x82)                     // X-Mms-Message-Type: m-notification-ind
        b(0x98); t("TX-9")                // Transaction-Id
        b(0x8D, 0x92)                     // Versión 1.2
        val from = "+50422334455/TYPE=PLMN"
        b(0x89, from.length + 2, 0x80); t(from) // From: address-present
        b(0x8A, 0x80)                     // Message-Class: personal
        b(0x8E, 0x02, 0x7A, 0x12)         // Message-Size: 31250
        b(0x88, 0x05, 0x81, 0x03, 0x09, 0x3A, 0x80) // Expiry: relativa 604800 s
        b(0x83); t("http://mmsc.operador.hn/m/abc") // Content-Location
        b(0xC5, 0x80)                     // cabecera desconocida (se salta)
        val pdu = PduReader.read(o.toByteArray())
        assertEquals(MessageType.NOTIFICATION_IND, pdu.headers.messageType)
        assertEquals("TX-9", pdu.headers.transactionId)
        assertEquals("+50422334455", pdu.headers.from)
        assertEquals(31250L, pdu.headers.messageSize)
        assertEquals("http://mmsc.operador.hn/m/abc", pdu.headers.contentLocation)
        assertEquals("personal", pdu.headers.messageClass)
    }

    @Test fun respuestaDeNotificacion() {
        val pdu = PduReader.read(PduWriter.notifyResponse("TX-9"))
        assertEquals(MessageType.NOTIFY_RESP_IND, pdu.headers.messageType)
        assertEquals("TX-9", pdu.headers.transactionId)
        assertEquals(NotifyStatus.RETRIEVED, pdu.headers.status)
    }

    @Test fun direcciones() {
        assertEquals("+50499887766/TYPE=PLMN", PduWriter.formatAddress("+504 9988-7766"))
        assertEquals("a@b.c", PduWriter.formatAddress("a@b.c"))
    }
}
