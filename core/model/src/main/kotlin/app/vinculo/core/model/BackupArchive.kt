package app.vinculo.core.model

import java.io.ByteArrayOutputStream

/**
 * Contenedor de la copia de mensajes v2: metadatos JSON + adjuntos binarios (partes de MMS).
 * Se cifra después con [BackupCrypto], igual que la copia v1 (que era solo JSON).
 *
 * Formato (enteros de 32 bits, big‑endian):
 * "NXBK" | versión (1 byte) | longitud JSON | JSON UTF‑8 | nº de adjuntos | (longitud | bytes)…
 *
 * La lectura comprueba cada longitud contra lo que queda: un archivo dañado o manipulado
 * falla con [CorruptArchiveException], nunca con un error de memoria o de índice.
 */
object BackupArchive {
    private val MAGIC = "NXBK".toByteArray(Charsets.US_ASCII)
    const val VERSION = 1

    class Archive(val json: String, val blobs: List<ByteArray>)

    class CorruptArchiveException(message: String) : Exception(message)

    /** true si [data] (ya descifrado) es un contenedor v2; si no, es la copia v1 en JSON. */
    fun isArchive(data: ByteArray): Boolean =
        data.size >= MAGIC.size && data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    fun write(json: String, blobs: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        out.write(MAGIC)
        out.write(VERSION)
        out.writeInt(jsonBytes.size)
        out.write(jsonBytes)
        out.writeInt(blobs.size)
        blobs.forEach { blob -> out.writeInt(blob.size); out.write(blob) }
        return out.toByteArray()
    }

    fun read(data: ByteArray): Archive {
        if (!isArchive(data)) throw CorruptArchiveException("No es una copia de NEXORA")
        var pos = MAGIC.size
        fun need(n: Int) { if (n < 0 || n > data.size - pos) throw CorruptArchiveException("Copia incompleta o dañada") }
        fun int(): Int {
            need(4)
            val v = ((data[pos].toInt() and 0xFF) shl 24) or ((data[pos + 1].toInt() and 0xFF) shl 16) or
                ((data[pos + 2].toInt() and 0xFF) shl 8) or (data[pos + 3].toInt() and 0xFF)
            pos += 4
            return v
        }
        need(1)
        val version = data[pos++].toInt() and 0xFF
        if (version != VERSION) throw CorruptArchiveException("Versión de copia no admitida: $version")
        val jsonLength = int()
        need(jsonLength)
        val json = String(data, pos, jsonLength, Charsets.UTF_8)
        pos += jsonLength
        val count = int()
        // Cada adjunto ocupa al menos 4 bytes: un recuento imposible se rechaza antes de reservar nada.
        if (count < 0 || count > (data.size - pos) / 4) throw CorruptArchiveException("Número de adjuntos inválido")
        val blobs = ArrayList<ByteArray>(count)
        repeat(count) {
            val length = int()
            need(length)
            blobs += data.copyOfRange(pos, pos + length)
            pos += length
        }
        if (pos != data.size) throw CorruptArchiveException("Datos sobrantes al final de la copia")
        return Archive(json, blobs)
    }

    private fun ByteArrayOutputStream.writeInt(v: Int) {
        write(v ushr 24); write(v ushr 16); write(v ushr 8); write(v)
    }
}
