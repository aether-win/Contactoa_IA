package app.vinculo.core.messaging.model

/** Estado de un mensaje enviado. Los recibidos usan [None]. */
enum class DeliveryStatus { None, Sending, Sent, Delivered, Failed }

/** Persona con la que se conversa, identificada con la agenda del sistema si existe. */
data class Participant(
    val address: String,
    val contactId: Long? = null,
    val lookupKey: String? = null,
    val name: String? = null,
    val photoUri: String? = null,
) {
    val title: String get() = name ?: address
}

data class Conversation(
    val threadId: Long,
    val participants: List<Participant>,
    val snippet: String,
    val date: Long,
    val unreadCount: Int,
    val isArchived: Boolean,
    val isPinned: Boolean,
    val draft: String?,
    val isLocked: Boolean = false,
) {
    val title: String get() = participants.joinToString(", ") { it.title }.ifEmpty { "?" }
    val isGroup: Boolean get() = participants.size > 1
}

/** Parte de un MMS: texto, imagen, vídeo, audio u otro archivo. */
data class MmsPart(
    val id: Long,
    val contentType: String,
    val text: String?,
    val uri: String,
    val name: String?,
) {
    val isImage get() = contentType.startsWith("image/")
    val isVideo get() = contentType.startsWith("video/")
    val isAudio get() = contentType.startsWith("audio/")
    val isText get() = contentType == "text/plain"
}

data class Message(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val isIncoming: Boolean,
    val status: DeliveryStatus,
    val subscriptionId: Int,
    val isRead: Boolean,
    val isMms: Boolean = false,
    val parts: List<MmsPart> = emptyList(),
) {
    /** Clave estable para listas (SMS y MMS tienen ids independientes). */
    val key: String get() = (if (isMms) "m" else "s") + id
}

data class SimCard(
    val subscriptionId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val color: Int,
)

/** Resultado de búsqueda dentro del texto de los mensajes. */
data class MessageHit(val message: Message, val participant: Participant)
