package app.vinculo.core.model

/** Código de verificación encontrado en un texto: [code] sin separadores y su posición. */
data class OtpMatch(val code: String, val start: Int, val end: Int, val score: Int)

/**
 * Detecta códigos de verificación (OTP, PIN, códigos de acceso) en mensajes, sin red ni
 * modelos externos. Combina varias señales y puntúa cada número candidato:
 *  - el mensaje debe hablar de verificación (código, PIN, OTP, clave, verify, login…);
 *  - cuanto más cerca de esas palabras está el número, más puntos;
 *  - longitudes típicas (6, luego 4–5, luego 7–8) puntúan más;
 *  - se descartan importes, fechas, horas, porcentajes, teléfonos y tarjetas, y se penalizan
 *    referencias de pedido, factura o cuenta.
 * Devuelve el candidato con más puntos si supera el umbral; si no, null.
 */
object OtpDetector {
    private const val THRESHOLD = 45

    private val keyword = Regex(
        "c[oó]digo|c[oó]d\\b|\\bcodes?\\b|\\botp\\b|\\bpin\\b|\\bclave\\b|contrase[ñn]a|password|passcode|\\btoken\\b|" +
            "verifica|verify|autentica|authenticat|\\b2fa\\b|one[- ]time|un solo uso|uso [uú]nico|temporal|" +
            "\\bacceso\\b|iniciar sesi[oó]n|inicio de sesi[oó]n|sign[- ]?in|log[- ]?in|confirma|seguridad|security|senha",
    )
    private val candidate = Regex("\\d{3,4}[ -]\\d{3,4}(?![\\d])|\\d+")
    private val alphanumeric = Regex(
        "(?:c[oó]digo|code|clave|pin|otp)[^\\n\\dA-Za-z]{0,3}(?:(?:es|is)\\s*:?\\s*)?([A-Z0-9]{4,10})\\b",
        RegexOption.IGNORE_CASE,
    )

    private val currencyBefore = Regex("(?:\\$|€|£|¥|\\bl\\.|\\blps\\.?|\\blempiras?|\\busd|\\bhnl|\\bmxn|\\beur|\\bcop|\\bars|\\bq\\.)\\s*$")
    private val unitAfter = Regex(
        "^\\s*(?:%|lempiras|d[oó]lares|dollars|usd|hnl|pesos|euros|gb|mb|kb|min\\b|minutos|minutes|segundos|seconds|horas|hours|d[ií]as|days|km|kg)",
    )
    private val phoneBefore = Regex("(?:\\+\\s*\\d{0,4}[\\s-]*$)|(?:(?:ll[aá]m(?:a|e|anos)|tel[eé]fono|\\btel\\.?|call|phone|whatsapp al|marca al|al n[uú]mero)[^\\d]{0,12}$)")
    private val referenceBefore = Regex(
        "(?:\\bref\\.?|referencia|pedido|orden|order|factura|invoice|cuenta|account|transacci[oó]n|tracking|gu[ií]a|\\bn[°ºo]\\.?|#|\\bid\\b|folio|cliente|contrato|p[oó]liza|recibo|receipt)[^\\d]{0,10}$",
    )
    private val cardBefore = Regex("(?:\\*{2,}|termina(?:da)? en|ending in|tarjeta|card|x{3,})[^\\d]{0,4}$")
    private val dateWords = Regex("(?:enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|setiembre|octubre|noviembre|diciembre|january|february|march|april|june|july|august|september|october|november|december|año|year|\\bde)\\s*$")

    fun detect(text: String): OtpMatch? {
        if (text.isBlank()) return null
        val lower = text.lowercase()
        val keywords = keyword.findAll(lower).map { it.range }.toList()
        val googleStyle = Regex("\\b[A-Z]-(\\d{4,8})\\b").find(text)
        if (keywords.isEmpty() && googleStyle == null) return null

        val found = ArrayList<OtpMatch>()
        googleStyle?.let { m ->
            val g = m.groups[1]!!
            found += OtpMatch(g.value, g.range.first, g.range.last + 1, 90)
        }
        for (m in candidate.findAll(text)) {
            score(text, lower, m.range, keywords)?.let(found::add)
        }
        // Códigos con letras (p. ej. «Código: A7K29B»), solo justo detrás de la palabra clave.
        for (m in alphanumeric.findAll(text)) {
            val g = m.groups[1] ?: continue
            val v = g.value
            if (v.any(Char::isLetter) && v.any(Char::isDigit) && v == v.uppercase()) {
                found += OtpMatch(v, g.range.first, g.range.last + 1, 60)
            }
        }
        return found.filter { it.score >= THRESHOLD }
            .maxWithOrNull(compareBy<OtpMatch> { it.score }.thenByDescending { -it.start })
    }

    private fun score(text: String, lower: String, range: IntRange, keywords: List<IntRange>): OtpMatch? {
        val start = range.first
        val end = range.last + 1
        val raw = text.substring(start, end)
        val digits = raw.filter(Char::isDigit)
        if (digits.length !in 3..10) return null

        val before = text.getOrNull(start - 1)
        val after = text.getOrNull(end)
        // Parte de una palabra («5GB», «abc123»), salvo el formato «G-123456», tratado aparte.
        if (before != null && before.isLetter()) return null
        if (after != null && after.isLetter()) return null
        // Fechas, horas y decimales: 12/05/2025, 10:30, 1.250, 3,5.
        if (before != null && before in "/:.,-" && text.getOrNull(start - 2)?.isDigit() == true) return null
        if (after != null && after in "/:" && text.getOrNull(end + 1)?.isDigit() == true) return null
        if (after != null && after in ".," && text.getOrNull(end + 1)?.isDigit() == true) return null
        if (before == '+') return null

        val prefix = lower.substring(maxOf(0, start - 30), start)
        val suffix = lower.substring(end, minOf(lower.length, end + 14))
        if (currencyBefore.containsMatchIn(prefix) || unitAfter.containsMatchIn(suffix)) return null
        if (phoneBefore.containsMatchIn(prefix)) return null

        var score = when (digits.length) {
            6 -> 30
            4, 5 -> 25
            7, 8 -> 20
            else -> 8
        }
        val distance = keywords.minOfOrNull { k ->
            when {
                k.last < start -> start - k.last
                k.first >= end -> k.first - end
                else -> 0
            }
        } ?: Int.MAX_VALUE
        score += when {
            distance <= 25 -> 40
            distance <= 60 -> 20
            distance < Int.MAX_VALUE -> 5
            else -> 0
        }
        // «código: 123456», «code is 123456», «es 123456».
        if (Regex("(?::|\\bes|\\bis|\\bson|\\bel)\\s*$").containsMatchIn(prefix)) score += 10
        if (referenceBefore.containsMatchIn(prefix)) score -= 60
        if (cardBefore.containsMatchIn(prefix)) score -= 70
        if (digits.length >= 9) score -= 25 // más parecido a un teléfono o cuenta
        val asNumber = digits.toIntOrNull()
        if (digits.length == 4 && asNumber != null && asNumber in 1900..2099 && dateWords.containsMatchIn(prefix)) score -= 60
        return OtpMatch(digits, start, end, score)
    }
}
