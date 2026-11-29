package app.vinculo.core.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Contenedor de la copia de mensajes v2 (JSON + adjuntos MMS). */
class BackupArchiveTest {
    private fun rechaza(data: ByteArray) {
        val e = runCatching { BackupArchive.read(data) }.exceptionOrNull()
        assertTrue("se esperaba CorruptArchiveException y llegó $e", e is BackupArchive.CorruptArchiveException)
    }

    @Test fun idaYVueltaConAdjuntos() {
        val blobs = listOf(ByteArray(0), byteArrayOf(1, 2, 3), ByteArray(100_000) { (it % 251).toByte() })
        val data = BackupArchive.write("""{"version":2,"texto":"ñandú 😀"}""", blobs)
        val read = BackupArchive.read(data)
        assertEquals("""{"version":2,"texto":"ñandú 😀"}""", read.json)
        assertEquals(3, read.blobs.size)
        blobs.indices.forEach { assertArrayEquals(blobs[it], read.blobs[it]) }
    }

    @Test fun sinAdjuntos() = assertEquals(0, BackupArchive.read(BackupArchive.write("{}", emptyList())).blobs.size)

    @Test fun distingueCopiaV1() {
        assertFalse(BackupArchive.isArchive("""{"version":1,"sms":[]}""".toByteArray()))
        assertFalse(BackupArchive.isArchive(ByteArray(0)))
        assertTrue(BackupArchive.isArchive(BackupArchive.write("{}", emptyList())))
    }

    @Test fun truncadoEnCualquierPuntoSeRechaza() {
        val data = BackupArchive.write("""{"a":1}""", listOf(byteArrayOf(9, 9, 9), byteArrayOf(7)))
        for (n in 0 until data.size) rechaza(data.copyOf(n))
    }

    @Test fun recuentoOLongitudEnormeSeRechazaSinReservarMemoria() {
        val base = BackupArchive.write("{}", emptyList())
        // Cambia el recuento de adjuntos (últimos 4 bytes) a 0x7FFFFFFF.
        rechaza(base.copyOf().also { for (i in base.size - 4 until base.size) it[i] = 0xFF.toByte(); it[base.size - 4] = 0x7F })
        // Longitud del JSON negativa.
        rechaza(base.copyOf().also { it[5] = 0xFF.toByte() })
    }

    @Test fun versionDesconocidaYBytesSobrantesSeRechazan() {
        val base = BackupArchive.write("{}", emptyList())
        rechaza(base.copyOf().also { it[4] = 9 })
        rechaza(base + byteArrayOf(0))
    }

    @Test fun combinadoConCifrado() {
        val pass = "contraseña".toCharArray()
        val enc = BackupCrypto.encrypt(BackupArchive.write("{}", listOf(byteArrayOf(5, 6))), pass)
        val read = BackupArchive.read(BackupCrypto.decrypt(enc, pass))
        assertArrayEquals(byteArrayOf(5, 6), read.blobs.single())
    }
}
