package app.vinculo.feature.messaging.common

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.core.content.getSystemService
import app.vinculo.feature.messaging.R

internal object SystemActions {
    fun dial(context: Context, number: String) =
        launch(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

    /** Abre el editor de contactos del sistema con el número ya escrito; ahí se elige cuenta (Google o teléfono). */
    fun addContact(context: Context, number: String) = launch(
        context,
        Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
            .putExtra(ContactsContract.Intents.Insert.PHONE, number),
    )

    fun open(context: Context, uri: String, mime: String) = launch(
        context,
        Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )

    fun copy(context: Context, text: String) {
        context.getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText("mensaje", text))
        Toast.makeText(context, R.string.m_copied, Toast.LENGTH_SHORT).show()
    }

    private fun launch(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.m_open_failed, Toast.LENGTH_SHORT).show()
        }
    }
}
