package app.vinculo.core.vcard

import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.DraftField
import app.vinculo.core.model.FieldLabel
import app.vinculo.core.model.PhotoChange
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Base64

/**
 * Lector de vCard 2.1, 3.0 y 4.0. Implementación propia: tolera archivos
 * imperfectos (líneas sueltas, mayúsculas/minúsculas, parámetros sin nombre).
 */
object VCardParser {

    private data class Property(val name: String, val params: Map<String, List<String>>, val value: String)

    fun parse(text: String): List<ContactDraft> {
        val contacts = mutableListOf<ContactDraft>()
        var current: MutableList<Property>? = null
        for (line in unfold(text)) {
            val prop = parseLine(line) ?: continue
            when {
                prop.name == "BEGIN" && prop.value.equals("VCARD", true) -> current = mutableListOf()
                prop.name == "END" && prop.value.equals("VCARD", true) -> {
                    current?.let { props -> build(props)?.let(contacts::add) }
                    current = null
                }
                else -> current?.add(prop)
            }
        }
        return contacts
    }

    // ------------------------------------------------------------ líneas

    /** Une líneas plegadas (espacio/tabulador inicial) y saltos suaves de quoted-printable. */
    internal fun unfold(text: String): List<String> {
        // Quita la marca BOM inicial (frecuente en archivos exportados en Windows/Outlook):
        // si se quedara, la primera línea no sería "BEGIN" y se perdería el primer contacto.
        val raw = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = mutableListOf<String>()
        var qpContinues = false
        for (line in raw) {
            when {
                qpContinues && out.isNotEmpty() -> out[out.lastIndex] = out.last().dropLast(1) + line
                (line.startsWith(" ") || line.startsWith("\t")) && out.isNotEmpty() ->
                    out[out.lastIndex] = out.last() + line.substring(1)
                else -> out += line
            }
            val last = out.lastOrNull().orEmpty()
            qpContinues = last.contains("QUOTED-PRINTABLE", ignoreCase = true) && last.endsWith("=")
        }
        return out.filter(String::isNotBlank)
    }

    private fun parseLine(line: String): Property? {
        val colon = findUnquoted(line, ':')
        if (colon <= 0) return null
        val head = line.substring(0, colon)
        val value = line.substring(colon + 1)
        val parts = splitUnquoted(head, ';')
        val name = parts.first().substringAfterLast('.').uppercase().trim() // quita "item1."
        val params = HashMap<String, MutableList<String>>()
        parts.drop(1).forEach { p ->
            val eq = p.indexOf('=')
            if (eq < 0) {
                params.getOrPut("TYPE") { mutableListOf() } += p.trim().uppercase() // vCard 2.1: ";CELL"
            } else {
                val key = p.substring(0, eq).trim().uppercase()
                p.substring(eq + 1).trim('"').split(',').forEach { v ->
                    params.getOrPut(key) { mutableListOf() } += v.trim().uppercase()
                }
            }
        }
        return Property(name, params, decode(value, params))
    }

    private fun decode(value: String, params: Map<String, List<String>>): String {
        val encoding = params["ENCODING"]?.firstOrNull()
        if (encoding == "QUOTED-PRINTABLE") {
            val charset = params["CHARSET"]?.firstOrNull()
                ?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
            return decodeQuotedPrintable(value, charset)
        }
        return value
    }

    internal fun decodeQuotedPrintable(value: String, charset: Charset): String {
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '=' && i + 2 <= value.lastIndex) {
                val hex = value.substring(i + 1, i + 3)
                val byte = hex.toIntOrNull(16)
                if (byte != null) { out.write(byte); i += 3; continue }
            }
            out.write(ch.toString().toByteArray(charset))
            i++
        }
        return out.toString(charset.name())
    }

    private fun findUnquoted(s: String, target: Char): Int {
        var quoted = false
        s.forEachIndexed { i, ch ->
            if (ch == '"') quoted = !quoted
            else if (ch == target && !quoted) return i
        }
        return -1
    }

    private fun splitUnquoted(s: String, sep: Char): List<String> {
        val parts = mutableListOf<String>()
        val sb = StringBuilder()
        var quoted = false
        s.forEach { ch ->
            when {
                ch == '"' -> { quoted = !quoted; sb.append(ch) }
                ch == sep && !quoted -> { parts += sb.toString(); sb.clear() }
                else -> sb.append(ch)
            }
        }
        parts += sb.toString()
        return parts
    }

    /** Separa por ';' respetando "\;" y quita los escapes. */
    internal fun components(value: String): List<String> {
        val parts = mutableListOf<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    else -> sb.append(next)
                }
                i += 2
                continue
            }
            if (ch == ';') { parts += sb.toString(); sb.clear() } else sb.append(ch)
            i++
        }
        parts += sb.toString()
        return parts
    }

    private fun text(value: String): String = components(value).joinToString(";").trim()

    // ------------------------------------------------------------ contacto

    private fun build(props: List<Property>): ContactDraft? {
        var draft = ContactDraft()
        var formatted = ""
        var hasN = false
        for (p in props) {
            val types = p.params["TYPE"].orEmpty()
            when (p.name) {
                "FN" -> formatted = text(p.value)
                "N" -> {
                    val n = components(p.value).map(String::trim)
                    hasN = n.any(String::isNotEmpty)
                    draft = draft.copy(
                        family = n.getOrElse(0) { "" },
                        given = n.getOrElse(1) { "" },
                        middle = n.getOrElse(2) { "" },
                        prefix = n.getOrElse(3) { "" },
                        suffix = n.getOrElse(4) { "" },
                    )
                }
                "NICKNAME" -> draft = draft.copy(nickname = text(p.value).substringBefore(','))
                "ORG" -> draft = draft.copy(company = components(p.value).firstOrNull()?.trim().orEmpty())
                "TITLE" -> draft = draft.copy(title = text(p.value))
                "NOTE" -> draft = draft.copy(note = text(p.value))
                "TEL" -> {
                    val number = text(p.value).removePrefix("tel:").removePrefix("TEL:")
                    if (number.isNotBlank()) draft = draft.copy(phones = draft.phones + DraftField(number, phoneLabel(types)))
                }
                "EMAIL" -> text(p.value).takeIf(String::isNotBlank)?.let {
                    draft = draft.copy(emails = draft.emails + DraftField(it, genericLabel(types)))
                }
                "ADR" -> {
                    val address = components(p.value).map(String::trim).filter(String::isNotEmpty).joinToString(", ")
                    if (address.isNotBlank()) draft = draft.copy(addresses = draft.addresses + DraftField(address, genericLabel(types)))
                }
                "URL" -> text(p.value).takeIf(String::isNotBlank)?.let {
                    draft = draft.copy(websites = draft.websites + DraftField(it, FieldLabel.Other))
                }
                "BDAY" -> normalizeDate(p.value)?.let {
                    draft = draft.copy(events = draft.events + DraftField(it, FieldLabel.Birthday))
                }
                "ANNIVERSARY", "X-ANNIVERSARY", "X-ANDROID-CUSTOM" -> if (p.name != "X-ANDROID-CUSTOM") {
                    normalizeDate(p.value)?.let { draft = draft.copy(events = draft.events + DraftField(it, FieldLabel.Anniversary)) }
                }
                "PHOTO" -> decodePhoto(p)?.let { draft = draft.copy(photoChange = PhotoChange.Set(it)) }
            }
        }
        if (!hasN && formatted.isNotBlank()) draft = draft.copy(given = formatted)
        return draft.takeUnless { it.isEmpty }
    }

    private fun decodePhoto(p: Property): ByteArray? {
        val value = p.value.trim()
        val base64 = when {
            value.startsWith("data:", ignoreCase = true) -> value.substringAfter("base64,", "")
            p.params["ENCODING"]?.any { it == "B" || it == "BASE64" } == true -> value
            else -> return null // URL remota: no se descarga (la app no usa Internet)
        }
        return runCatching { Base64.getMimeDecoder().decode(base64) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun phoneLabel(types: List<String>): FieldLabel = when {
        "FAX" in types -> FieldLabel.Fax
        "CELL" in types || "MOBILE" in types -> FieldLabel.Mobile
        "HOME" in types -> FieldLabel.Home
        "WORK" in types -> FieldLabel.Work
        "MAIN" in types || "PREF" in types -> FieldLabel.Main
        else -> custom(types) ?: FieldLabel.Other
    }

    private fun genericLabel(types: List<String>): FieldLabel = when {
        "HOME" in types -> FieldLabel.Home
        "WORK" in types -> FieldLabel.Work
        "CELL" in types || "MOBILE" in types -> FieldLabel.Mobile
        else -> custom(types) ?: FieldLabel.Other
    }

    private fun custom(types: List<String>): FieldLabel? =
        types.firstOrNull { it.startsWith("X-") && it.length > 2 }
            ?.let { FieldLabel.Custom(it.removePrefix("X-").lowercase().replaceFirstChar(Char::uppercase)) }

    /** Acepta 19900512, 1990-05-12, --0512, --05-12 y fechas con hora; devuelve yyyy-MM-dd o --MM-dd. */
    internal fun normalizeDate(raw: String): String? {
        val v = raw.trim().substringBefore('T')
        Regex("""^(\d{4})-?(\d{2})-?(\d{2})$""").find(v)?.let { m ->
            val (y, mo, d) = m.destructured
            return "$y-$mo-$d"
        }
        Regex("""^--(\d{2})-?(\d{2})$""").find(v)?.let { m ->
            val (mo, d) = m.destructured
            return "--$mo-$d"
        }
        return null
    }
}
