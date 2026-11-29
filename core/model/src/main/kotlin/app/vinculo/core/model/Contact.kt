package app.vinculo.core.model

/** Datos mínimos para pintar una fila de la lista. */
data class ContactSummary(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val photoThumbUri: String?,
    val isFavorite: Boolean,
    val primaryPhone: String?,
) {
    /** Texto normalizado (sin tildes, minúsculas) precalculado para buscar rápido. */
    val searchKey: String = TextNormalizer.normalize(displayName)

    /** Solo los dígitos del teléfono principal, para buscar por número. */
    val phoneDigits: String = primaryPhone?.filter(Char::isDigit).orEmpty()

    /** Letra de la sección alfabética a la que pertenece el contacto. */
    val sectionLetter: Char = TextNormalizer.sectionLetterOf(displayName)
}

/** Ficha completa de un contacto. */
data class ContactDetail(
    val id: Long,
    val lookupKey: String,
    val name: PersonName,
    val photoUri: String?,
    val isFavorite: Boolean,
    val organization: Organization?,
    val phones: List<LabeledValue>,
    val emails: List<LabeledValue>,
    val addresses: List<LabeledValue>,
    val websites: List<LabeledValue>,
    val events: List<LabeledValue>,
    val note: String?,
    val appActions: List<AppAction> = emptyList(),
)

data class PersonName(
    val display: String,
    val prefix: String? = null,
    val given: String? = null,
    val middle: String? = null,
    val family: String? = null,
    val suffix: String? = null,
    val nickname: String? = null,
)

data class Organization(val company: String?, val title: String?) {
    val isEmpty: Boolean get() = company.isNullOrBlank() && title.isNullOrBlank()
}

/** Un valor con su etiqueta: un teléfono "Móvil", un correo "Trabajo", etc. */
data class LabeledValue(val value: String, val label: FieldLabel)

sealed interface FieldLabel {
    data object Mobile : FieldLabel
    data object Home : FieldLabel
    data object Work : FieldLabel
    data object Main : FieldLabel
    data object Fax : FieldLabel
    data object Birthday : FieldLabel
    data object Anniversary : FieldLabel
    data object Other : FieldLabel
    data class Custom(val text: String) : FieldLabel
}
