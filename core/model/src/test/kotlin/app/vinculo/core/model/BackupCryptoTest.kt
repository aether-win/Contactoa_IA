package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {
    @Test fun cifraYDescifra() {
        val data = "Hola ñandú 😀".repeat(100).toByteArray()
        val enc = BackupCrypto.encrypt(data, "clave segura".toCharArray())
        assertEquals(String(data), String(BackupCrypto.decrypt(enc, "clave segura".toCharArray())))
    }

    @Test fun contrasenaIncorrecta() {
        val enc = BackupCrypto.encrypt("x".toByteArray(), "a".toCharArray())
        val failed = runCatching { BackupCrypto.decrypt(enc, "b".toCharArray()) }.exceptionOrNull()
        assertTrue(failed is BackupCrypto.WrongPasswordException)
    }
}
