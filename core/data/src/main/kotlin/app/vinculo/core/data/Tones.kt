package app.vinculo.core.data

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.os.Build
import java.nio.ByteBuffer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Para qué es un tono: llamada (bucle, flujo de tono) o mensaje (corto, flujo de notificación). */
enum class ToneKind(val ringtoneType: Int, val usage: Int) {
    Call(RingtoneManager.TYPE_RINGTONE, AudioAttributes.USAGE_NOTIFICATION_RINGTONE),
    Message(RingtoneManager.TYPE_NOTIFICATION, AudioAttributes.USAGE_NOTIFICATION),
}

/** Un tono que se puede elegir: del sistema o añadido por el usuario. */
data class ToneOption(val uri: String, val title: String, val custom: Boolean)

/**
 * Tonos de llamada y de mensaje: los que trae Android (RingtoneManager, sin permisos) y los
 * que el usuario añade desde un archivo. Los archivos se copian a la carpeta privada de la
 * app («tonos/»), así siguen sonando aunque se borre o mueva el original. Para que la
 * interfaz del sistema pueda reproducir un tono propio de mensaje, se le da permiso de
 * lectura solo a ese archivo (FileProvider), nunca a otras apps.
 */
class Tones(context: Context) {
    private val app = context.applicationContext

    /** Tonos del sistema para [kind] (memoria interna: no hace falta permiso de almacenamiento). */
    suspend fun systemTones(kind: ToneKind): List<ToneOption> = withContext(Dispatchers.IO) {
        runCatching {
            val manager = RingtoneManager(app).apply { setType(kind.ringtoneType) }
            val cursor = manager.cursor
            val list = ArrayList<ToneOption>()
            while (cursor.moveToNext()) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX).orEmpty()
                val uri = manager.getRingtoneUri(cursor.position)?.toString() ?: continue
                list += ToneOption(uri, title, custom = false)
            }
            list.distinctBy { it.uri }
        }.getOrDefault(emptyList())
    }

    /** Tono predeterminado actual de Android para [kind]. */
    fun systemDefault(kind: ToneKind): Uri? =
        runCatching { RingtoneManager.getActualDefaultRingtoneUri(app, kind.ringtoneType) }.getOrNull()
            ?: RingtoneManager.getDefaultUri(kind.ringtoneType)

    /** Uri que hay que reproducir para lo guardado en ajustes (vacío = predeterminado; silencio = null). */
    fun resolve(stored: String, kind: ToneKind): Uri? = when {
        stored == AppSettings.SILENT_TONE -> null
        stored.isBlank() -> systemDefault(kind)
        isCustom(stored) && !customFile(stored).exists() -> systemDefault(kind) // archivo perdido
        else -> Uri.parse(stored)
    }

    /** Nombre visible del tono guardado. */
    fun titleOf(stored: String, kind: ToneKind, custom: List<CustomTone>): String? = when {
        stored.isBlank() || stored == AppSettings.SILENT_TONE -> null
        else -> custom.firstOrNull { it.uri == stored }?.title
            ?: runCatching { RingtoneManager.getRingtone(app, Uri.parse(stored))?.getTitle(app) }.getOrNull()
    }

    fun isCustom(uri: String): Boolean = uri.startsWith("content://" + VinculoFileProvider.authority(app) + "/tonos/")

    private fun customFile(uri: String): File = File(dir(), Uri.parse(uri).lastPathSegment.orEmpty())

    private fun dir(): File = File(app.filesDir, "tonos").apply { mkdirs() }

    /**
     * Copia el audio elegido por el usuario (selector de documentos) a la carpeta privada.
     * De un **vídeo** se extrae solo su pista de sonido (sin volver a codificarla), así el tono
     * pesa poco. Rechaza lo que no sea audio ni vídeo, o un tono de más de [MAX_BYTES].
     */
    suspend fun import(source: Uri): Result<CustomTone> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = app.contentResolver
            val type = resolver.getType(source).orEmpty()
            if (type.startsWith("video/")) return@runCatching importVideo(source)
            require(type.startsWith("audio/") || type == "application/ogg") { "no_audio" }
            var name = "tono"
            var size = -1L
            resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    name = c.getString(0)?.takeIf(String::isNotBlank) ?: name
                    size = if (c.isNull(1)) -1 else c.getLong(1)
                }
            }
            require(size <= MAX_BYTES) { "grande" }
            val extension = name.substringAfterLast('.', "").takeIf { it.length in 1..5 }?.lowercase() ?: "audio"
            val target = File(dir(), "tono_${System.currentTimeMillis()}.$extension")
            resolver.openInputStream(source).use { input ->
                requireNotNull(input) { "sin_acceso" }
                target.outputStream().use { out ->
                    val copied = input.copyTo(out)
                    if (copied > MAX_BYTES) { target.delete(); throw IllegalArgumentException("grande") }
                }
            }
            val uri = VinculoFileProvider.uriFor(app, target).toString()
            CustomTone(uri = uri, title = name.substringBeforeLast('.').ifBlank { name })
        }
    }

    private fun displayName(source: Uri): String =
        app.contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }?.takeIf(String::isNotBlank) ?: "video"

    /** Pista de sonido de un vídeo → archivo de audio propio (.m4a, .ogg o .webm). */
    private fun importVideo(source: Uri): CustomTone {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(app, source, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            } ?: throw IllegalArgumentException("sin_sonido")
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            val (container, extension) = when {
                mime == MediaFormat.MIMETYPE_AUDIO_AAC -> MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 to "m4a"
                mime == MediaFormat.MIMETYPE_AUDIO_OPUS && Build.VERSION.SDK_INT >= 29 -> MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG to "ogg"
                mime == MediaFormat.MIMETYPE_AUDIO_VORBIS -> MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM to "webm"
                else -> throw IllegalArgumentException("formato")
            }
            val target = File(dir(), "tono_${System.currentTimeMillis()}.$extension")
            val muxer = MediaMuxer(target.absolutePath, container)
            try {
                extractor.selectTrack(track)
                val out = muxer.addTrack(format)
                muxer.start()
                val buffer = ByteBuffer.allocate(1 shl 20)
                val info = MediaCodec.BufferInfo()
                var written = 0L
                while (true) {
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    info.set(0, size, extractor.sampleTime, if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(out, buffer, info)
                    written += size
                    if (written > MAX_BYTES) throw IllegalArgumentException("grande")
                    extractor.advance()
                }
                muxer.stop()
            } catch (e: Exception) {
                target.delete()
                throw e
            } finally {
                runCatching { muxer.release() }
            }
            val name = displayName(source)
            return CustomTone(uri = VinculoFileProvider.uriFor(app, target).toString(), title = name.substringBeforeLast('.').ifBlank { name })
        } finally {
            extractor.release()
        }
    }

    /** Borra el archivo de un tono propio. */
    fun delete(uri: String) {
        if (isCustom(uri)) customFile(uri).delete()
    }

    /**
     * La interfaz del sistema (SystemUI) reproduce los sonidos de notificación: necesita
     * permiso de lectura sobre el archivo del tono propio. Se vuelve a dar antes de cada
     * notificación porque el permiso se pierde al reiniciar.
     */
    fun grantToSystem(uri: Uri) {
        if (!isCustom(uri.toString())) return
        for (pkg in SYSTEM_PLAYERS) {
            runCatching { app.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    companion object {
        const val MAX_BYTES = 15L * 1024 * 1024
        private val SYSTEM_PLAYERS = listOf("com.android.systemui", "android")
    }
}

/** Reproduce un tono para escucharlo antes de elegirlo (se detiene solo a los 12 s). */
class TonePreview(context: Context) {
    private val app = context.applicationContext
    private var player: MediaPlayer? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val stopper = Runnable { stop() }
    var onStopped: (() -> Unit)? = null

    fun play(uri: Uri, kind: ToneKind) {
        stop()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(kind.usage).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(app, uri)
                setOnCompletionListener { stop() }
                setOnErrorListener { _, _, _ -> stop(); true }
                prepare()
                start()
            }
        }.getOrNull()
        if (player == null) onStopped?.invoke() else handler.postDelayed(stopper, 12_000)
    }

    fun stop() {
        handler.removeCallbacks(stopper)
        player?.let { runCatching { it.stop() }; it.release() }
        val wasPlaying = player != null
        player = null
        if (wasPlaying) onStopped?.invoke()
    }
}
