// Sustituto mínimo de JUnit para ejecutar las pruebas sin Gradle (solo herramientas/pruebas-jvm).
package org.junit
annotation class Test
object Assert {
    @JvmStatic fun assertEquals(e: Any?, a: Any?) { if (e != a) throw AssertionError("esperado <$e> obtenido <$a>") }
    @JvmStatic fun assertEquals(m: String, e: Any?, a: Any?) { if (e != a) throw AssertionError("$m: <$e> vs <$a>") }
    @JvmStatic fun assertTrue(c: Boolean) { if (!c) throw AssertionError("falso") }
    @JvmStatic fun assertTrue(m: String, c: Boolean) { if (!c) throw AssertionError(m) }
    @JvmStatic fun assertArrayEquals(e: ByteArray, a: ByteArray) { if (!e.contentEquals(a)) throw AssertionError("arrays") }
}
