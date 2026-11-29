package app.vinculo.core.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Proveedor de archivos propio (clase con nombre propio para no chocar con otros FileProvider). */
class VinculoFileProvider : FileProvider() {
    companion object {
        fun authority(context: Context) = context.packageName + ".archivos"

        /** Carpeta temporal privada: "mms" o "compartir". */
        fun dir(context: Context, name: String): File = File(context.cacheDir, name).apply { mkdirs() }

        fun uriFor(context: Context, file: File): Uri = getUriForFile(context, authority(context), file)
    }
}
