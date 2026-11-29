package app.vinculo.feature.detail

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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

    private fun launch(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.detail_no_app, Toast.LENGTH_SHORT).show()
        }
    }
}
