// Sustituto mínimo de JUnit para ejecutar las pruebas sin Gradle (solo herramientas/pruebas-jvm).
// Solo contiene métodos que también existen en JUnit 4, para que las pruebas compilen igual con Gradle.
package org.junit
annotation class Test
object Assert {
    @JvmStatic fun assertEquals(e: Any?, a: Any?) { if (e != a) throw AssertionError("esperado <$e> obtenido <$a>") }
    @JvmStatic fun assertEquals(m: String, e: Any?, a: Any?) { if (e != a) throw AssertionError("$m: <$e> vs <$a>") }
    @JvmStatic fun assertTrue(c: Boolean) { if (!c) throw AssertionError("falso") }
    @JvmStatic fun assertTrue(m: String, c: Boolean) { if (!c) throw AssertionError(m) }
    @JvmStatic fun assertFalse(c: Boolean) { if (c) throw AssertionError("verdadero") }
    @JvmStatic fun assertFalse(m: String, c: Boolean) { if (c) throw AssertionError(m) }
    @JvmStatic fun assertNull(o: Any?) { if (o != null) throw AssertionError("no es nulo: <$o>") }
    @JvmStatic fun assertNotNull(o: Any?) { if (o == null) throw AssertionError("es nulo") }
    @JvmStatic fun fail(m: String) { throw AssertionError(m) }
    @JvmStatic fun assertArrayEquals(e: ByteArray, a: ByteArray) { if (!e.contentEquals(a)) throw AssertionError("arrays") }
}
