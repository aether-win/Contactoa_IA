package app.vinculo.navigation

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import app.vinculo.core.messaging.Messaging
import app.vinculo.core.messaging.receive.addressesFromUri

/** Peticiones que llegan desde fuera de la app (notificaciones, otras apps). */
sealed interface ExternalRequest {
    data class OpenThread(val threadId: Long) : ExternalRequest
    data class Compose(val address: String, val text: String?) : ExternalRequest
    data class Share(val text: String) : ExternalRequest
    data class ViewContact(val uri: String) : ExternalRequest
    data class EditContact(val uri: String) : ExternalRequest
    data class InsertContact(val name: String?, val phone: String?, val email: String?) : ExternalRequest
    data class InsertOrEdit(val phone: String?, val email: String?) : ExternalRequest
    data class ImportVcard(val uri: Uri) : ExternalRequest
    /** Marcar un número (DIAL / tel:) desde otra app: abre Teléfono con el número escrito. */
    data class Dial(val number: String?) : ExternalRequest

    companion object {
        private val smsSchemes = setOf("sms", "smsto", "mms", "mmsto")
        private val vcardTypes = setOf("text/vcard", "text/x-vcard", "text/directory")

        fun from(intent: Intent?): ExternalRequest? {
            intent ?: return null
            val threadId = intent.getLongExtra(Messaging.EXTRA_THREAD_ID, -1)
            if (threadId >= 0) return OpenThread(threadId)

            val data = intent.data
            val type = intent.type?.lowercase()
            val action = intent.action

            if ((action == Intent.ACTION_SENDTO || action == Intent.ACTION_VIEW) && (data?.scheme?.lowercase() ?: "") in smsSchemes) {
                val address = data?.let(::addressesFromUri)?.firstOrNull() ?: return null
                val text = intent.getStringExtra("sms_body") ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                return Compose(address, text)
            }
            if (action == Intent.ACTION_DIAL || (action == Intent.ACTION_VIEW && data?.scheme?.lowercase() == "tel")) {
                return Dial(data?.takeIf { it.scheme.equals("tel", true) }?.schemeSpecificPart)
            }
            if (type != null && type in vcardTypes) {
                val uri = if (action == Intent.ACTION_SEND) stream(intent) else data
                return uri?.let(::ImportVcard)
            }
            if (action == Intent.ACTION_SEND && type == "text/plain") {
                return intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf(String::isNotBlank)?.let(::Share)
            }
            val phone = intent.getStringExtra(ContactsContract.Intents.Insert.PHONE)
            val email = intent.getStringExtra(ContactsContract.Intents.Insert.EMAIL)
            return when (action) {
                Intent.ACTION_INSERT -> InsertContact(intent.getStringExtra(ContactsContract.Intents.Insert.NAME), phone, email)
                Intent.ACTION_INSERT_OR_EDIT -> InsertOrEdit(phone, email)
                Intent.ACTION_EDIT -> data?.let { EditContact(it.toString()) }
                Intent.ACTION_VIEW, ContactsContract.QuickContact.ACTION_QUICK_CONTACT, "com.android.contacts.action.QUICK_CONTACT" ->
                    data?.takeIf { it.authority == ContactsContract.AUTHORITY || it.authority == "contacts" }?.let { ViewContact(it.toString()) }
                else -> null
            }
        }

        @Suppress("DEPRECATION")
        private fun stream(intent: Intent): Uri? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else intent.getParcelableExtra(Intent.EXTRA_STREAM)
    }
}
