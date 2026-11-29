package app.vinculo.core.vcard

import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.FieldLabel
import java.util.Base64

/**
 * Escribe contactos en formato vCard 3.0 (RFC 2426), compatible con la mayoría
 * de aplicaciones y servicios. Implementación propia del proyecto Vínculo.
 */
object VCardWriter {

    fun write(contacts: List<ContactDraft>, out: Appendable) {
        contacts.forEach { writeOne(it, out) }
    }

    fun write(contacts: List<ContactDraft>): String = buildString { write(contacts, this) }

    private fun writeOne(c: ContactDraft, out: Appendable) {
        val lines = mutableListOf<String>()
        lines += "BEGIN:VCARD"
        lines += "VERSION:3.0"
        lines += "N:" + listOf(c.family, c.given, c.middle, c.prefix, c.suffix).joinToString(";") { escape(it) }
        lines += "FN:" + escape(c.displayName)
        if (c.nickname.isNotBlank()) lines += "NICKNAME:" + escape(c.nickname)
        if (c.company.isNotBlank()) lines += "ORG:" + escape(c.company)
        if (c.title.isNotBlank()) lines += "TITLE:" + escape(c.title)
        c.phones.filter { it.value.isNotBlank() }.forEach { lines += "TEL" + typeParam(it.label, phone = true) + ":" + escape(it.value) }
        c.emails.filter { it.value.isNotBlank() }.forEach { lines += "EMAIL" + typeParam(it.label) + ":" + escape(it.value) }
        c.addresses.filter { it.value.isNotBlank() }.forEach {
            // Solo guardamos la dirección completa: va en el componente "calle".
            lines += "ADR" + typeParam(it.label) + ":;;" + escape(it.value) + ";;;;"
        }
        c.websites.filter { it.value.isNotBlank() }.forEach { lines += "URL:" + escape(it.value) }
        c.events.filter { it.value.isNotBlank() }.forEach {
            when (it.label) {
                FieldLabel.Birthday -> lines += "BDAY:" + it.value
                FieldLabel.Anniversary -> lines += "X-ANNIVERSARY:" + it.value
                else -> Unit
            }
        }
        if (c.note.isNotBlank()) lines += "NOTE:" + escape(c.note)
        c.effectivePhoto?.let { lines += "PHOTO;ENCODING=b;TYPE=JPEG:" + Base64.getEncoder().encodeToString(it) }
        lines += "END:VCARD"
        lines.forEach { out.append(fold(it)).append("\r\n") }
    }

    private fun typeParam(label: FieldLabel, phone: Boolean = false): String = when (label) {
        FieldLabel.Mobile -> if (phone) ";TYPE=CELL" else ""
        FieldLabel.Home -> ";TYPE=HOME"
        FieldLabel.Work -> ";TYPE=WORK"
        FieldLabel.Main -> ";TYPE=PREF"
        FieldLabel.Fax -> ";TYPE=FAX"
        is FieldLabel.Custom -> ";TYPE=" + "X-" + label.text.filter { it.isLetterOrDigit() || it == '-' }.ifEmpty { "OTRO" }
        else -> ""
    }

    internal fun escape(value: String): String = buildString {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                ';' -> append("\\;")
                ',' -> append("\\,")
                '\n' -> append("\\n")
                '\r' -> Unit
                else -> append(ch)
            }
        }
    }

    /** Pliega líneas a 75 octetos UTF‑8 sin partir caracteres multibyte. */
    internal fun fold(line: String): String {
        if (line.toByteArray(Charsets.UTF_8).size <= 75) return line
        val result = StringBuilder()
        var bytes = 0
        var limit = 75
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val chars = Character.charCount(cp)
            val size = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8).size
            if (bytes + size > limit) {
                result.append("\r\n ")
                bytes = 0
                limit = 74 // el espacio inicial cuenta
            }
            result.appendCodePoint(cp)
            bytes += size
            i += chars
        }
        return result.toString()
    }
}
