package app.vinculo.core.model

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado de copias de seguridad: AES‑256‑GCM con clave derivada de la contraseña
 * (PBKDF2‑HMAC‑SHA256, 210 000 iteraciones, sal aleatoria).
 * Formato: "VINCULO1" | sal(16) | iv(12) | datos cifrados + etiqueta(16).
 */
object BackupCrypto {
    private val MAGIC = "VINCULO1".toByteArray()
    private const val ITERATIONS = 210_000
    private const val SALT = 16
    private const val IV = 12

    class WrongPasswordException : Exception("Contraseña incorrecta o archivo dañado")

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT).also(random::nextBytes)
        val iv = ByteArray(IV).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        return MAGIC + salt + iv + cipher.doFinal(plain)
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (data.size < MAGIC.size + SALT + IV + 16 || !data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw WrongPasswordException()
        }
        var p = MAGIC.size
        val salt = data.copyOfRange(p, p + SALT); p += SALT
        val iv = data.copyOfRange(p, p + IV); p += IV
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
            cipher.updateAAD(MAGIC)
            cipher.doFinal(data, p, data.size - p)
        } catch (_: javax.crypto.AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    private fun key(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }
}
