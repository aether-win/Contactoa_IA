package app.vinculo.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpDetectorTest {
    private fun code(text: String) = OtpDetector.detect(text)?.code

    @Test
    fun ejemplosDelEnunciado() {
        assertEquals("483921", code("Tu código de WhatsApp es 483921."))
        assertEquals("729104", code("Código de verificación: 729104"))
        assertEquals("815672", code("Use 815672 para verificar su cuenta."))
        assertEquals("4287", code("Tu PIN temporal es 4287."))
        assertEquals("915204", code("El código para iniciar sesión es 915204."))
    }

    @Test
    fun otrosFormatos() {
        assertEquals("123456", code("123456 is your Instagram code. Don't share it."))
        assertEquals("483921", code("Your verification code is G-483921"))
        assertEquals("483921", code("Código: 483 921"))
        assertEquals("483921", code("Tu código es 483-921, válido por 10 minutos"))
        assertEquals("55210", code("Banco: tu clave de acceso es 55210"))
        assertEquals("A7K29B", code("Tu código: A7K29B"))
        assertEquals("1234", code("<#> Tu código de Uber es 1234. abcDEF1234"))
        assertEquals("987654", code("Seu código de verificação é 987654"))
        assertEquals("741852", code("[Tigo] OTP 741852 para confirmar la transacción"))
    }

    @Test
    fun conVariosNumerosEligeElCodigo() {
        assertEquals("5521", code("Pagaste L. 1,250.00 en la orden 778899. Tu código de confirmación es 5521"))
        assertEquals("483921", code("Tu código es 483921. Si no lo pediste llama al +504 2222-3333"))
        assertEquals("306912", code("Compra con tarjeta terminada en 4321 por $25. Código de seguridad: 306912"))
        assertEquals("664411", code("Pedido #998877 listo. Para retirarlo usa el código 664411"))
        assertEquals("112233", code("Código 112233. Vence el 12/05/2026 a las 10:30"))
    }

    @Test
    fun sinCodigo() {
        assertNull(code("Hola, ¿nos vemos mañana a las 10:30?"))
        assertNull(code("Te transferí L. 2500 para el pago"))
        assertNull(code("Mi número nuevo es 9964-3422"))
        assertNull(code("La reunión es el 15/12/2026"))
        assertNull(code("Tienes 3 mensajes nuevos"))
        assertNull(code(""))
    }

    @Test
    fun descartaImportesFechasYTelefonosAunqueHayaPalabraClave() {
        assertNull(code("Tu código promocional vence el 5 de diciembre de 2026"))
        assertNull(code("Código de cliente: llama al 22223333 para más información"))
        assertNull(code("Verifica el pago de $150000"))
        assertNull(code("Tu contraseña vence en 30 días"))
    }
}
