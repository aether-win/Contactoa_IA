package app.vinculo.core.model

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType
import com.google.i18n.phonenumbers.PhoneNumberUtil.ValidationResult
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** País o territorio con numeración telefónica propia (lista de libphonenumber). */
data class Country(
    /** Código ISO 3166-1 alfa-2 en mayúsculas («HN»). */
    val iso: String,
    /** Nombre en el idioma de la app («Honduras»). */
    val name: String,
    /** Prefijo internacional sin «+» (504). */
    val callingCode: Int,
) {
    /** Bandera como emoji (letras indicadoras regionales). */
    val flag: String get() = PhoneNumbers.flag(iso)
    internal val searchKey: String = TextNormalizer.normalize(name)
}

/** Tipo de número según las reglas del país. */
enum class NumberKind { Mobile, Fixed, FixedOrMobile, TollFree, Other }

/** Resultado de validar lo escrito para un país. */
sealed interface PhoneValidation {
    data object Empty : PhoneValidation
    /** Aún faltan dígitos (no es un error mientras se escribe). */
    data object TooShort : PhoneValidation
    data object TooLong : PhoneValidation
    /** Longitud posible, pero el número no existe en la numeración de ese país. */
    data object Invalid : PhoneValidation
    data class Valid(val e164: String, val kind: NumberKind) : PhoneValidation
}

/** Número separado en país y dígitos nacionales, para mostrarlo en el campo con selector. */
data class SplitNumber(val region: String, val national: String)

/**
 * Numeración telefónica internacional con libphonenumber (Apache 2.0): países y prefijos,
 * formato mientras se escribe, validación real, E.164 y detección del país de un número
 * pegado. No se mantiene ninguna tabla propia de reglas por país.
 */
object PhoneNumbers {
    /** País inicial al crear un contacto. */
    const val DEFAULT_REGION = "HN"

    private val util: PhoneNumberUtil by lazy { PhoneNumberUtil.getInstance() }
    private val countryCache = ConcurrentHashMap<String, List<Country>>()

    fun flag(iso: String): String {
        if (iso.length != 2 || !iso.all { it in 'A'..'Z' }) return "🌐"
        return iso.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    }

    fun callingCode(region: String): Int = util.getCountryCodeForRegion(region)

    /** Todos los países y territorios de la biblioteca, por nombre (orden alfabético del idioma). */
    fun countries(locale: Locale = Locale("es")): List<Country> = countryCache.getOrPut(locale.toLanguageTag()) {
        val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
        util.supportedRegions
            .map { iso -> Country(iso, Locale("", iso).getDisplayCountry(locale).ifBlank { iso }, util.getCountryCodeForRegion(iso)) }
            .sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    fun country(iso: String, locale: Locale = Locale("es")): Country? = countries(locale).firstOrNull { it.iso == iso }

    /**
     * Búsqueda por nombre (sin acentos ni mayúsculas, también por palabras), por prefijo
     * («504», «+504») o por código ISO («HN»). Primero los que empiezan por lo buscado.
     */
    fun search(list: List<Country>, query: String): List<Country> {
        val q = query.trim()
        if (q.isEmpty()) return list
        val digits = q.removePrefix("+").trim()
        if (digits.isNotEmpty() && digits.all(Char::isDigit)) {
            return list.filter { it.callingCode.toString().startsWith(digits) }
                .sortedBy { if (it.callingCode.toString() == digits) 0 else 1 }
        }
        val norm = TextNormalizer.normalize(q)
        val iso = q.uppercase()
        return list.mapNotNull { c ->
            val rank = when {
                c.iso == iso -> 0
                c.searchKey.startsWith(norm) -> 1
                c.searchKey.split(' ', '-', '(').any { it.startsWith(norm) } -> 2
                c.searchKey.contains(norm) -> 3
                else -> null
            }
            rank?.let { it to c }
        }.sortedBy { it.first }.map { it.second }
    }

    // ------------------------------------------------------------------ escribir

    /**
     * Formato nacional mientras se escribe («99643422» en HN → «9964-3422»). Solo inserta
     * separadores: los dígitos no cambian, así el cursor se puede mapear contando dígitos.
     */
    fun formatAsYouType(region: String, digits: String): String {
        val clean = digits.filter(Char::isDigit)
        if (clean.isEmpty()) return ""
        val formatter = util.getAsYouTypeFormatter(region)
        var out = ""
        clean.forEach { out = formatter.inputDigit(it) }
        return if (out.count(Char::isDigit) == clean.length) out else clean
    }

    /** Número móvil de ejemplo del país (dígitos nacionales), para el texto de ayuda. */
    fun exampleNational(region: String): String = runCatching {
        util.getExampleNumberForType(region, PhoneNumberType.MOBILE)?.let(util::getNationalSignificantNumber)
    }.getOrNull().orEmpty()

    /** Posición en el texto formateado tras [digitCount] dígitos. */
    fun formattedOffset(formatted: String, digitCount: Int): Int {
        if (digitCount <= 0) return 0
        var seen = 0
        formatted.forEachIndexed { i, ch ->
            if (ch.isDigit()) {
                seen++
                if (seen == digitCount) return i + 1
            }
        }
        return formatted.length
    }

    /** Cuántos dígitos hay antes de [offset] en el texto formateado. */
    fun digitsBefore(formatted: String, offset: Int): Int =
        formatted.take(offset.coerceIn(0, formatted.length)).count(Char::isDigit)

    fun validate(region: String, national: String): PhoneValidation {
        val digits = national.filter(Char::isDigit)
        if (digits.isEmpty()) return PhoneValidation.Empty
        val number = parseOrNull(digits, region) ?: return PhoneValidation.Invalid
        return when (util.isPossibleNumberWithReason(number)) {
            ValidationResult.TOO_SHORT -> PhoneValidation.TooShort
            ValidationResult.TOO_LONG -> PhoneValidation.TooLong
            ValidationResult.INVALID_COUNTRY_CODE -> PhoneValidation.Invalid
            else -> if (util.isValidNumberForRegion(number, region)) {
                PhoneValidation.Valid(util.format(number, PhoneNumberFormat.E164), kindOf(number))
            } else {
                PhoneValidation.Invalid
            }
        }
    }

    private fun kindOf(number: PhoneNumber): NumberKind = when (util.getNumberType(number)) {
        PhoneNumberType.MOBILE -> NumberKind.Mobile
        PhoneNumberType.FIXED_LINE -> NumberKind.Fixed
        PhoneNumberType.FIXED_LINE_OR_MOBILE -> NumberKind.FixedOrMobile
        PhoneNumberType.TOLL_FREE -> NumberKind.TollFree
        else -> NumberKind.Other
    }

    /**
     * Texto pegado o escrito con prefijo («+504 9964-3422», «00 34 600…», «50499643422»):
     * detecta el país y devuelve los dígitos nacionales. Null si no se puede reconocer como
     * número internacional (entonces se tratan como dígitos del país elegido).
     */
    fun detect(text: String, currentRegion: String): SplitNumber? {
        val trimmed = text.trim()
        val digits = trimmed.filter(Char::isDigit)
        if (digits.isEmpty()) return null
        val international = when {
            trimmed.startsWith("+") -> "+$digits"
            digits.startsWith("00") && digits.length > 6 -> "+" + digits.drop(2)
            else -> null
        }
        if (international != null) return split(parseOrNull(international, currentRegion) ?: return null)
        // Sin «+»: si no es válido como número nacional pero sí con el prefijo delante
        // (p. ej. «50499643422» pegado con Honduras elegido), se toma como internacional.
        val asNational = parseOrNull(digits, currentRegion)
        if (asNational != null && util.isValidNumberForRegion(asNational, currentRegion)) {
            // libphonenumber ya quita el prefijo del país si venía delante («504…» en HN).
            val national = util.getNationalSignificantNumber(asNational)
            return if (national != digits.trimStart('0') && digits.endsWith(national)) split(asNational) else null
        }
        val asInternational = parseOrNull("+$digits", currentRegion) ?: return null
        return if (util.isValidNumber(asInternational)) split(asInternational) else null
    }

    /** Separa un número guardado (en E.164 o como se escribió) en país y dígitos nacionales. */
    fun split(stored: String, defaultRegion: String = DEFAULT_REGION): SplitNumber? {
        val number = parseOrNull(stored, defaultRegion) ?: return null
        return split(number)
    }

    private fun split(number: PhoneNumber): SplitNumber? {
        val region = util.getRegionCodeForNumber(number)
            ?: util.getRegionCodeForCountryCode(number.countryCode).takeIf { it != "ZZ" }
            ?: return null
        return SplitNumber(region, util.getNationalSignificantNumber(number))
    }

    /** E.164 («+50499643422») si el número es válido; null si no. */
    fun toE164(text: String, region: String = DEFAULT_REGION): String? {
        val number = parseOrNull(text, region) ?: return null
        return if (util.isValidNumber(number)) util.format(number, PhoneNumberFormat.E164) else null
    }

    /** Formato legible internacional («+504 9964-3422»); si no se reconoce, el texto tal cual. */
    fun display(text: String, defaultRegion: String = DEFAULT_REGION): String {
        val number = parseOrNull(text, defaultRegion) ?: return text
        return if (util.isValidNumber(number)) util.format(number, PhoneNumberFormat.INTERNATIONAL) else text
    }

    /** Mismo número aunque esté escrito distinto (espacios, guiones, con o sin prefijo). */
    fun same(a: String, b: String, region: String = DEFAULT_REGION): Boolean {
        val x = parseOrNull(a, region) ?: return false
        val y = parseOrNull(b, region) ?: return false
        return when (util.isNumberMatch(x, y)) {
            PhoneNumberUtil.MatchType.EXACT_MATCH, PhoneNumberUtil.MatchType.NSN_MATCH -> true
            else -> false
        }
    }

    private fun parseOrNull(text: String, region: String): PhoneNumber? = try {
        util.parse(text, region)
    } catch (_: NumberParseException) {
        null
    }
}
