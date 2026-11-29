package app.vinculo.feature.detail

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContentUris
import android.content.Intent
import android.provider.ContactsContract
import app.vinculo.core.data.VinculoFileProvider
import app.vinculo.core.model.AppAction
import android.net.Uri
import android.widget.Toast
import androidx.core.content.getSystemService

/**
 * Acciones rápidas. Todas delegan en otras apps del sistema y no requieren
 * permisos peligrosos (ver ADR-0006).
 */
internal object QuickActions {
    fun dial(context: Context, number: String) =
        launch(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

    fun sms(context: Context, number: String) =
        launch(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

    fun email(context: Context, address: String) =
        launch(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)))

    fun map(context: Context, address: String) =
        launch(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address))))

    fun web(context: Context, url: String) {
        val full = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        launch(context, Intent(Intent.ACTION_VIEW, Uri.parse(full)))
    }

    fun copy(context: Context, text: String) {
        context.getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText(text, text))
        Toast.makeText(context, R.string.detail_copied, Toast.LENGTH_SHORT).show()
    }

    /** Abre la acción registrada por otra app (p. ej. "Mensaje a +504… en WhatsApp"). */
    fun openAppAction(context: Context, action: AppAction) = launch(
        context,
        Intent(Intent.ACTION_VIEW).setDataAndType(
            ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, action.dataId), action.mimeType,
        ),
    )

    fun appName(context: Context, packageName: String?): String = packageName?.let { pkg ->
        runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
    }.orEmpty()

    /** Comparte el contacto como archivo .vcf mediante el proveedor de archivos propio. */
    fun shareVcard(context: Context, name: String, vcard: String) {
        runCatching {
            val dir = VinculoFileProvider.dir(context, "compartir")
            dir.listFiles()?.forEach { it.delete() }
            val file = java.io.File(dir, name.replace(Regex("[^A-Za-z0-9 _-]"), "_").ifBlank { "contacto" } + ".vcf")
            file.writeText(vcard)
            val uri = VinculoFileProvider.uriFor(context, file)
            val intent = Intent(Intent.ACTION_SEND)
                .setType("text/x-vcard")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, null))
        }
    }

    private fun launch(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.detail_no_app, Toast.LENGTH_SHORT).show()
        }
    }
}
