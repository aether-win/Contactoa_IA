package app.vinculo.core.model

data class ContactGroup(
    val id: Long,
    val title: String,
    val account: AccountRef,
    val memberCount: Int,
    val readOnly: Boolean,
)

/** Acción que otra app (WhatsApp, Telegram, Signal…) registró para un contacto. */
data class AppAction(
    val dataId: Long,
    val mimeType: String,
    val label: String,
    val packageName: String?,
)
