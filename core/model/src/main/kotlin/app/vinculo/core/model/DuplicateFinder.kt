package app.vinculo.core.model

/**
 * Detecta posibles duplicados. Dos contactos se consideran el mismo si:
 * - tienen el mismo nombre normalizado (sin tildes, espacios ni mayúsculas), o
 * - comparten un teléfono (últimos 8 dígitos) o un correo.
 * Un número local de 7 dígitos coincide con cualquier número más largo que termine igual
 * ("123-4567" ~ "+1 555 123-4567"); dos números largos se siguen comparando por 8 dígitos.
 * Los grupos se unen de forma transitiva (A~B y B~C ⇒ {A,B,C}).
 * Solo propone grupos: la app nunca une ni borra contactos sin que el usuario lo confirme.
 */
object DuplicateFinder {

    data class Candidate(
        val id: Long,
        val name: String,
        val phones: List<String>,
        val emails: List<String>,
    )

    fun find(candidates: List<Candidate>): List<List<Candidate>> {
        if (candidates.size < 2) return emptyList()
        val parent = IntArray(candidates.size) { it }
        fun root(i: Int): Int {
            var r = i
            while (parent[r] != r) r = parent[r]
            var x = i
            while (parent[x] != r) { val next = parent[x]; parent[x] = r; x = next }
            return r
        }
        fun join(a: Int, b: Int) { parent[root(a)] = root(b) }

        val firstByKey = HashMap<String, Int>()
        candidates.forEachIndexed { index, c ->
            keysOf(c).forEach { key ->
                val previous = firstByKey.putIfAbsent(key, index)
                if (previous != null) join(previous, index)
            }
        }
        // Números de 7 dígitos: se buscan al final de los números largos, sin registrar estos
        // últimos como clave de 7 (así dos números largos distintos no se unen entre sí).
        candidates.forEachIndexed { index, c ->
            c.phones.forEach { phone ->
                val digits = phone.filter(Char::isDigit)
                if (digits.length > SHORT_LOCAL) firstByKey["t:" + digits.takeLast(SHORT_LOCAL)]?.let { join(it, index) }
            }
        }
        return candidates.indices
            .groupBy(::root)
            .values
            .filter { it.size > 1 }
            .map { group -> group.map(candidates::get) }
            .sortedBy { TextNormalizer.normalize(it.first().name) }
    }

    /** Longitud mínima de un número que se compara (número local sin prefijo). */
    private const val SHORT_LOCAL = 7

    private fun keysOf(c: Candidate): Set<String> = buildSet {
        val name = TextNormalizer.normalize(c.name).filter(Char::isLetterOrDigit)
        if (name.length >= 3) add("n:$name")
        c.phones.forEach { phone ->
            val digits = phone.filter(Char::isDigit)
            if (digits.length >= SHORT_LOCAL) add("t:" + digits.takeLast(8))
        }
        c.emails.forEach { email ->
            val clean = email.trim().lowercase()
            if ('@' in clean) add("e:$clean")
        }
    }
}
