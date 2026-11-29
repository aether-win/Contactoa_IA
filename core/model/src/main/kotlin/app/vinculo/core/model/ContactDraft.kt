package app.vinculo.core.model

/** Cuenta del sistema donde vive un contacto. `name`/`type` nulos = solo en el teléfono. */
data class AccountRef(val name: String?, val type: String?) {
    val isLocal: Boolean get() = name == null && type == null

    companion object {
        val Local = AccountRef(null, null)
    }
}

/** Un valor editable. `dataId` es la fila existente en el proveedor (null = nuevo). */
data class DraftField(
    val value: String = "",
    val label: FieldLabel = FieldLabel.Mobile,
    val dataId: Long? = null,
)

sealed interface PhotoChange {
    data object Unchanged : PhotoChange
    data object Remove : PhotoChange
    /** Imagen JPEG lista para guardar. */
    class Set(val jpeg: ByteArray) : PhotoChange
}

/**
 * Borrador de contacto: lo que edita el usuario y lo que se importa/exporta en vCard.
 * Sirve tanto para crear (contactId nulo) como para editar.
 */
data class ContactDraft(
    val contactId: Long? = null,
    val rawContactId: Long? = null,
    val account: AccountRef = AccountRef.Local,
    val nameDataId: Long? = null,
    val prefix: String = "",
    val given: String = "",
    val middle: String = "",
    val family: String = "",
    val suffix: String = "",
    val nicknameDataId: Long? = null,
    val nickname: String = "",
    val organizationDataId: Long? = null,
    val company: String = "",
    val title: String = "",
    val noteDataId: Long? = null,
    val note: String = "",
    val phones: List<DraftField> = emptyList(),
    val emails: List<DraftField> = emptyList(),
    val addresses: List<DraftField> = emptyList(),
    val websites: List<DraftField> = emptyList(),
    val events: List<DraftField> = emptyList(),
    val photoDataId: Long? = null,
    /** Foto actual (para mostrar y exportar). */
    val currentPhoto: ByteArray? = null,
    val photoChange: PhotoChange = PhotoChange.Unchanged,
    /** Filas que existían al abrir el editor; las que falten al guardar se borran. */
    val originalDataIds: Set<Long> = emptySet(),
) {
    val displayName: String
        get() = listOf(prefix, given, middle, family, suffix)
            .map(String::trim).filter(String::isNotEmpty).joinToString(" ")
            .ifEmpty { nickname.trim() }
            .ifEmpty { company.trim() }

    /** Un contacto necesita al menos un nombre, organización, teléfono o correo. */
    val isEmpty: Boolean
        get() = displayName.isEmpty() &&
            phones.none { it.value.isNotBlank() } &&
            emails.none { it.value.isNotBlank() }

    /** Foto que se verá tras guardar. */
    val effectivePhoto: ByteArray?
        get() = when (val change = photoChange) {
            PhotoChange.Unchanged -> currentPhoto
            PhotoChange.Remove -> null
            is PhotoChange.Set -> change.jpeg
        }
}
