fun main(args: Array<String>) {
    var fallos = 0
    for (cn in args) {
        val k = Class.forName(cn); val o = k.getDeclaredConstructor().newInstance()
        k.declaredMethods.filter { it.isAnnotationPresent(org.junit.Test::class.java) }.forEach { m ->
            try { m.invoke(o); println("OK    $cn.${m.name}") } catch (e: java.lang.reflect.InvocationTargetException) { fallos++; println("FALLO $cn.${m.name}: ${e.targetException}") }
        }
    }
    if (fallos > 0) System.exit(1)
}
