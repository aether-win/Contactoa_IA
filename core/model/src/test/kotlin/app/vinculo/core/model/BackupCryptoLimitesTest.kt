package app.vinculo.core.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Casos límite del cifrado de copias (AES‑256‑GCM + PBKDF2). */
class BackupCryptoLimitesTest {
    private val pass = "contraseña 🔐".toCharArray()

    private fun rechaza(data: ByteArray, password: CharArray = pass) {
        val error = runCatching { BackupCrypto.decrypt(data, password) }.exceptionOrNull()
        assertTrue("se esperaba WrongPasswordException y llegó $error", error is BackupCrypto.WrongPasswordException)
    }

    @Test fun contenidoVacio() {
        val enc = BackupCrypto.encrypt(ByteArray(0), pass)
        assertEquals(0, BackupCrypto.decrypt(enc, pass).size)
    }

    @Test fun formatoConservaCabeceraVinculo1() {
        // Compatibilidad: las copias hechas antes de la marca NEXORA deben seguir abriéndose.
        // La cabecera "VINCULO1" es parte del formato y no se renombra.
        val enc = BackupCrypto.encrypt("x".toByteArray(), pass)
        assertEquals("VINCULO1", String(enc.copyOfRange(0, 8)))
        assertEquals(8 + 16 + 12 + 1 + 16, enc.size)
    }

    @Test fun salYNonceAleatoriosEnCadaCifrado() {
        val a = BackupCrypto.encrypt("igual".toByteArray(), pass)
        val b = BackupCrypto.encrypt("igual".toByteArray(), pass)
        assertFalse(a.copyOfRange(8, 36).contentEquals(b.copyOfRange(8, 36)))
        assertFalse(a.contentEquals(b))
    }

    @Test fun datosAlteradosSeRechazan() {
        val enc = BackupCrypto.encrypt("mensaje privado".toByteArray(), pass)
        // Un byte cambiado en la sal, el nonce, los datos o la etiqueta invalida el archivo.
        listOf(10, 30, 40, enc.size - 1).forEach { i ->
            val bad = enc.copyOf().also { it[i] = (it[i].toInt() xor 0x01).toByte() }
            rechaza(bad)
        }
    }

    @Test fun cabeceraAlteradaSeRechaza() {
        val enc = BackupCrypto.encrypt("x".toByteArray(), pass)
        rechaza(enc.copyOf().also { it[0] = 'X'.code.toByte() })
    }

    @Test fun archivoTruncadoOVacioSeRechaza() {
        val enc = BackupCrypto.encrypt("mensaje".toByteArray(), pass)
        rechaza(ByteArray(0))
        rechaza(enc.copyOf(8))
        rechaza(enc.copyOf(8 + 16 + 12 + 15))
        rechaza(enc.copyOf(enc.size - 1))
    }

    @Test fun contrasenaVaciaFuncionaPeroNoAbreConOtra() {
        val enc = BackupCrypto.encrypt("x".toByteArray(), CharArray(0))
        assertEquals("x", String(BackupCrypto.decrypt(enc, CharArray(0))))
        rechaza(enc, "a".toCharArray())
    }

    @Test fun contenidoGrande() {
        val data = ByteArray(4 * 1024 * 1024) { (it * 31 % 256).toByte() }
        val enc = BackupCrypto.encrypt(data, pass)
        assertArrayEquals(data, BackupCrypto.decrypt(enc, pass))
    }

    @Test fun elMensajeDeErrorNoContieneDatos() {
        val enc = BackupCrypto.encrypt("SECRETO-123".toByteArray(), pass)
        val error = runCatching { BackupCrypto.decrypt(enc, "otra".toCharArray()) }.exceptionOrNull()
        assertFalse(error.toString().contains("SECRETO"))
        assertFalse(error.toString().contains("otra"))
    }
}
