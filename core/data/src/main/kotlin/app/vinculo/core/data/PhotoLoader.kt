package app.vinculo.core.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Carga fotos de contacto (miniaturas o fotos grandes) desde el proveedor del sistema,
 * reduciéndolas al tamaño pedido y guardándolas en una caché en memoria.
 */
class PhotoLoader(private val resolver: ContentResolver) {

    private val cache = object : LruCache<String, Bitmap>(cacheSizeBytes()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    suspend fun load(uri: String, targetSizePx: Int): Bitmap? {
        val key = "$uri@$targetSizePx"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { decode(uri, targetSizePx) }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    private fun decode(uri: String, targetSizePx: Int): Bitmap? {
        val parsed = uri.toUri()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val smallest = minOf(bounds.outWidth, bounds.outHeight)
        while (smallest / (sample * 2) >= targetSizePx) sample *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return resolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private companion object {
        /** 1/16 de la memoria disponible para la app, en bytes. */
        fun cacheSizeBytes(): Int = (Runtime.getRuntime().maxMemory() / 16).toInt()
    }
}
