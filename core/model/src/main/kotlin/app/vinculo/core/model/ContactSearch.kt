package app.vinculo.core.model

/**
 * Filtro de búsqueda de la lista. Cada palabra de la consulta debe aparecer
 * en el nombre (en cualquier orden); si la consulta tiene 3 o más dígitos,
 * también coincide por número de teléfono.
 */
object ContactSearch {
    fun filter(contacts: List<ContactSummary>, query: String): List<ContactSummary> {
        val clean = query.trim()
        if (clean.isEmpty()) return contacts

        val words = TextNormalizer.normalize(clean).split(' ').filter(String::isNotBlank)
        val digits = clean.filter(Char::isDigit)
        val searchByPhone = digits.length >= 3

        return contacts.filter { contact ->
            val byName = words.all { contact.searchKey.contains(it) }
            val byPhone = searchByPhone && contact.phoneDigits.contains(digits)
            byName || byPhone
        }
    }
}
