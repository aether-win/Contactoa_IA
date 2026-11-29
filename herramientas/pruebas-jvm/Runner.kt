// Ejecutor mínimo: corre los métodos @Test de las clases indicadas y resume el resultado.
fun main(args: Array<String>) {
    var fallos = 0
    var total = 0
    for (cn in args) {
        val k = Class.forName(cn)
        k.declaredMethods.filter { it.isAnnotationPresent(org.junit.Test::class.java) }.sortedBy { it.name }.forEach { m ->
            total++
            try {
                m.invoke(k.getDeclaredConstructor().newInstance()); println("OK    $cn.${m.name}")
            } catch (e: java.lang.reflect.InvocationTargetException) {
                fallos++; println("FALLO $cn.${m.name}: ${e.targetException}")
            }
        }
    }
    println("Resumen: ${total - fallos} correctas, $fallos fallidas, $total en total.")
    if (fallos > 0) System.exit(1)
}
