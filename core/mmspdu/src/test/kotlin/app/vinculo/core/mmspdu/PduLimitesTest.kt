package app.vinculo.core.mmspdu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Random

/**
 * Casos límite y entradas malformadas del formato PDU de MMS.
 * Los PDU llegan del operador (o de cualquiera, vía WAP Push), así que el lector debe
 * terminar siempre y fallar solo con PduException, sin colgarse ni agotar la memoria.
 */
class PduLimitesTest {

    // ------------------------------------------------------------------ utilidades

    private class Bytes {
        val out = ByteArrayOutputStream()
        fun b(vararg v: Int) = apply { v.forEach { out.write(it) } }
        fun t(s: String) = apply { out.write(s.toByteArray()); out.write(0) }
        fun raw(a: ByteArray) = apply { out.write(a) }
        fun get(): ByteArray = out.toByteArray()
    }

    /** Ejecuta [block] con un límite de tiempo: un bucle infinito hace fallar la prueba. */
    private fun terminaEn(ms: Long, block: () -> Unit) {
        var error: Throwable? = null
        val hilo = Thread { try { block() } catch (t: Throwable) { error = t } }
        hilo.isDaemon = true
        hilo.start()
        hilo.join(ms)
        if (hilo.isAlive) fail("no terminó en $ms ms (posible bucle infinito)")
        error?.let { throw it }
    }

    /** Leer [bytes] debe terminar devolviendo un PDU o lanzando PduException; nada más. */
    private fun leeOSeRechazaLimpio(bytes: ByteArray) {
        try {
            PduReader.read(bytes)
        } catch (_: PduException) {
            // rechazo seguro
        } catch (t: Throwable) {
            fail("excepción no controlada ${t.javaClass.simpleName}: ${t.message} con ${bytes.size} bytes")
        }
    }

    private fun rechaza(bytes: ByteArray) {
        val e = runCatching { PduReader.read(bytes) }.exceptionOrNull()
        assertTrue("se esperaba PduException y llegó $e", e is PduException)
    }

    private fun envioDePrueba(): ByteArray = PduWriter.sendRequest(
        recipients = listOf("+504 9988-7766"),
        parts = listOf(
            PduWriter.OutgoingPart("image/jpeg", ByteArray(300) { it.toByte() }, "foto.jpg"),
            PduWriter.OutgoingPart("text/plain", "Hola".toByteArray(), "texto.txt"),
        ),
        transactionId = "T1",
        dateSeconds = 1_700_000_000,
    )

    // ------------------------------------------------------------------ malformados

    @Test fun entradaVaciaSeRechaza() = rechaza(ByteArray(0))

    @Test fun sinTipoDeMensajeSeRechaza() = rechaza(Bytes().b(0x98).t("TX").get())

    @Test fun contentTypeAntesDelTipoDeMensajeSeRechaza() =
        // Content-Type marca el inicio del cuerpo: si aún no hay X-Mms-Message-Type, el PDU no es válido.
        rechaza(Bytes().b(0x84, 0x83).raw("hola".toByteArray()).get())

    @Test fun longitudDeValorEnormeSeRechazaSinColgarse() = terminaEn(2_000) {
        // From con Value-length = 31 + uintvar enorme (desborda Int): antes hacía retroceder el lector.
        rechaza(Bytes().b(0x8C, 0x82).b(0x89, 31, 0x8F, 0xFF, 0xFF, 0xFF, 0x7F, 0x80).t("+504").get())
    }

    @Test fun longitudDeValorMayorQueLoQueQuedaSeRechaza() =
        rechaza(Bytes().b(0x8C, 0x82).b(0x89, 30, 0x80).t("+504").get())

    @Test fun cabeceraDesconocidaConLongitudEnormeSeRechaza() = terminaEn(2_000) {
        rechaza(Bytes().b(0x8C, 0x82).b(0xC5, 31, 0x8F, 0xFF, 0xFF, 0xFF, 0x7F).get())
    }

    @Test fun numeroDePartesEnormeNoAgotaMemoria() = terminaEn(2_000) {
        // Content-Type multipart (0xB3 = vnd.wap.multipart.related) y un recuento de 2^35-1 partes.
        val bytes = Bytes().b(0x8C, 0x84, 0x84, 0xB3).b(0x8F, 0xFF, 0xFF, 0xFF, 0x7F).get()
        leeOSeRechazaLimpio(bytes)
    }

    @Test fun parteConLongitudesNegativasOEnormesSeRechaza() = terminaEn(2_000) {
        // 1 parte cuya longitud de cabeceras desborda Int.
        rechaza(Bytes().b(0x8C, 0x84, 0x84, 0xB3).b(0x01).b(0x8F, 0xFF, 0xFF, 0xFF, 0x7F).b(0x05).b(0x83).get())
        // 1 parte que dice tener más datos de los que hay.
        rechaza(Bytes().b(0x8C, 0x84, 0x84, 0xB3).b(0x01).b(0x01).b(0x8F, 0x7F).b(0x83).raw("abc".toByteArray()).get())
    }

    @Test fun uintvarDemasiadoLargoSeRechaza() =
        rechaza(Bytes().b(0x8C, 0x84, 0x84, 0xB3).b(0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0x01).get())

    @Test fun longIntegerDemasiadoLargoSeRechaza() = rechaza(Bytes().b(0x8C, 0x82).b(0x85, 9, 1, 2, 3, 4, 5, 6, 7, 8, 9).get())

    @Test fun pduTruncadoEnCualquierPuntoTerminaLimpio() = terminaEn(10_000) {
        val bytes = envioDePrueba()
        for (n in 0 until bytes.size) leeOSeRechazaLimpio(bytes.copyOf(n))
    }

    @Test fun bytesAleatoriosTerminanLimpio() = terminaEn(20_000) {
        val random = Random(20261128)
        repeat(3_000) {
            val data = ByteArray(random.nextInt(256)).also(random::nextBytes)
            if (data.isNotEmpty()) data[0] = 0x8C.toByte() // que empiece como un PDU para llegar más lejos
            leeOSeRechazaLimpio(data)
        }
    }

    @Test fun pduValidoConBytesAlteradosTerminaLimpio() = terminaEn(20_000) {
        val random = Random(42)
        val base = envioDePrueba()
        repeat(3_000) {
            val data = base.copyOf()
            repeat(1 + random.nextInt(4)) { data[random.nextInt(data.size)] = random.nextInt(256).toByte() }
            leeOSeRechazaLimpio(data)
        }
    }

    // ------------------------------------------------------------------ contenido válido

    @Test fun recuperacionConCharsetLatin1YVariasPartes() {
        // m-retrieve-conf construido a mano: From, Date, Subject en ISO-8859-1 y 3 partes.
        val subject = "Canción".toByteArray(kotlin.text.Charsets.ISO_8859_1)
        val textLatin = "Hola, ¿qué tal?".toByteArray(kotlin.text.Charsets.ISO_8859_1)
        val image = ByteArray(1000) { (it % 200).toByte() }
        val smil = "<smil><body><par><img src=\"a.png\"/></par></body></smil>".toByteArray()

        val p = Bytes()
        p.b(0x8C, 0x84)                                  // m-retrieve-conf
        p.b(0x98).t("R-1")                               // Transaction-Id
        p.b(0x8D, 0x93)                                  // versión 1.3
        p.b(0x8B).t("msg-77")                            // Message-Id
        p.b(0x85, 0x04, 0x65, 0x53, 0xF1, 0x00)          // Date
        val from = "+50422334455/TYPE=PLMN"
        p.b(0x89, from.length + 2, 0x80).t(from)          // From
        p.b(0x96, subject.size + 2, 0x84).raw(subject).b(0) // Subject: charset ISO-8859-1 (MIB 4)
        // Content-Type: multipart.related; type=application/smil; start=<s>
        val ct = Bytes().b(0xB3, 0x89).t("application/smil").b(0x8A).t("<s>").get()
        p.b(0x84, ct.size).raw(ct)
        p.b(0x03)                                        // 3 partes

        fun writePart(ctBytes: ByteArray, extra: ByteArray, data: ByteArray) {
            val headers = ctBytes + extra
            fun uintvar(v: Int): ByteArray = if (v < 128) byteArrayOf(v.toByte()) else byteArrayOf((0x80 or (v shr 7)).toByte(), (v and 0x7F).toByte())
            p.raw(uintvar(headers.size)).raw(uintvar(data.size)).raw(headers).raw(data)
        }
        // SMIL: tipo textual
        writePart(Bytes().t("application/smil").get(), Bytes().b(0xC0, 0x22).t("<s>").get(), smil)
        // Texto Latin-1: Content-Type con longitud: text/plain (0x83) + charset (0x81) = 4 (0x84)
        writePart(Bytes().b(0x03, 0x83, 0x81, 0x84).get(), Bytes().b(0x8E).t("t.txt").get(), textLatin)
        // Imagen PNG (0xA0 = índice 0x20 de la tabla WSP) con nombre: Content-Location
        writePart(Bytes().b(0xA0).get(), Bytes().b(0x8E).t("a.png").get(), image)

        val pdu = PduReader.read(p.get())
        assertEquals(MessageType.RETRIEVE_CONF, pdu.headers.messageType)
        assertEquals("R-1", pdu.headers.transactionId)
        assertEquals(0x13, pdu.headers.version)
        assertEquals("msg-77", pdu.headers.messageId)
        assertEquals("+50422334455", pdu.headers.from)
        assertEquals("Canción", pdu.headers.subject)
        assertEquals("<s>", pdu.headers.contentType?.params?.get("start"))
        assertEquals(listOf("application/smil", "text/plain", "image/png"), pdu.parts.map { it.contentType })
        assertEquals("<s>", pdu.parts[0].contentId)
        assertEquals("Hola, ¿qué tal?", pdu.parts[1].text())
        assertEquals("t.txt", pdu.parts[1].fileName)
        assertEquals("a.png", pdu.parts[2].fileName)
        assertArrayEquals(image, pdu.parts[2].data)
        assertEquals("Hola, ¿qué tal?", PduReader.joinText(pdu.parts))
    }

    @Test fun envioConVariosAdjuntosYNombresRepetidos() {
        val parts = listOf(
            PduWriter.OutgoingPart("image/jpeg", byteArrayOf(1), "foto.jpg"),
            PduWriter.OutgoingPart("image/jpeg", byteArrayOf(2), "FOTO.jpg"),
            PduWriter.OutgoingPart("video/mp4", ByteArray(70_000) { 3 }, "vídeo de prueba.mp4"),
            PduWriter.OutgoingPart("text/plain", "texto".toByteArray(), ""),
            PduWriter.OutgoingPart("application/pdf", byteArrayOf(4, 5), "doc.pdf"),
        )
        val pdu = PduReader.read(PduWriter.sendRequest(listOf("99887766", "22334455", "a@b.hn"), parts, transactionId = "T2"))
        assertEquals(3, pdu.headers.to.size)
        assertEquals(6, pdu.parts.size) // SMIL + 5
        val names = pdu.parts.drop(1).map { it.fileName }
        assertEquals("los nombres deben ser únicos", names.size, names.map { it?.lowercase() }.toSet().size)
        assertEquals("v_deo_de_prueba.mp4", names[2])
        assertEquals(70_000, pdu.parts[3].data.size)
        val smil = pdu.parts[0].text()
        listOf("<img", "<video", "<text", "<ref").forEach { assertTrue("SMIL sin $it", smil.contains(it)) }
        names.forEach { assertTrue("SMIL no referencia $it", smil.contains("src=\"$it\"")) }
    }

    @Test fun envioRequiereDestinatariosYContenido() {
        assertTrue(runCatching { PduWriter.sendRequest(emptyList(), listOf(PduWriter.OutgoingPart("text/plain", byteArrayOf(1), "t"))) }.isFailure)
        assertTrue(runCatching { PduWriter.sendRequest(listOf("1"), emptyList()) }.isFailure)
    }

    @Test fun informeDeEntregaSolicitado() {
        val pdu = PduReader.read(
            PduWriter.sendRequest(listOf("1234567"), listOf(PduWriter.OutgoingPart("text/plain", byteArrayOf(65), "t")), requestDeliveryReport = true),
        )
        assertEquals(true, pdu.headers.deliveryReport)
        assertEquals(false, pdu.headers.readReport)
    }

    @Test fun respuestaDiferidaYRechazada() {
        assertEquals(NotifyStatus.DEFERRED, PduReader.read(PduWriter.notifyResponse("X", NotifyStatus.DEFERRED)).headers.status)
        assertEquals(NotifyStatus.REJECTED, PduReader.read(PduWriter.notifyResponse("X", NotifyStatus.REJECTED)).headers.status)
    }

    @Test fun charsetDesconocidoUsaUtf8() {
        assertEquals("ñ", PduPart("text/plain", "ñ".toByteArray(), charset = 99999).text())
        assertEquals("ñ", PduPart("text/plain", "ñ".toByteArray(kotlin.text.Charsets.ISO_8859_1), charset = 4).text())
    }

    @Test fun cuerpoVacioTrasContentTypeMultipart() {
        val pdu = PduReader.read(Bytes().b(0x8C, 0x84, 0x98).t("T").b(0x84, 0xB3).get())
        assertTrue(pdu.parts.isEmpty())
    }
}
