package app.vinculo.core.model

/** Tipo de lo escrito en el marcador; decide cómo se ejecuta. */
enum class CodeKind {
    /** Número de teléfono normal: se llama. */
    PhoneNumber,
    /** Número corto de servicio sin «#» final (*611): también se llama. */
    ShortNumber,
    /** USSD (*594#, #123#): consulta al operador, con respuesta en texto. */
    Ussd,
    /** Servicio suplementario GSM (MMI: *#21#, **21*número#, ##002#, *43#): lo procesa la red. */
    Supplementary,
    /** Código secreto del sistema (*#*#4636#*#*): lo atienden apps del propio teléfono. */
    DialerSecret,
    /** Información del equipo (*#06# IMEI): solo la muestra el marcador del sistema. */
    DeviceInfo,
    /** No es válido (caracteres no permitidos, «#» mal colocado, demasiado largo). */
    Invalid,
    Empty,
}

data class CodeAnalysis(val kind: CodeKind, val code: String, val problem: CodeProblem? = null)

enum class CodeProblem { BadCharacters, TooLong, MissingHash, Malformed }

/**
 * Distingue números, códigos USSD, servicios suplementarios (MMI de 3GPP TS 22.030) y códigos
 * del equipo. Los servicios suplementarios usan los códigos de servicio (SC) del estándar;
 * cualquier otro código entre «*» o «#» y terminado en «#» se trata como USSD del operador.
 */
object MmiClassifier {
    /** USSD: máximo de 182 caracteres (3GPP TS 23.038/24.090). */
    const val MAX_USSD = 182

    /** Códigos de servicio GSM (SC) de 3GPP TS 22.030 (desvíos, restricciones, espera, CLIP/CLIR, PIN). */
    private val serviceCodes = setOf(
        "002", "004", "21", "67", "61", "62", // desvíos
        "33", "330", "331", "332", "333", "35", "351", "353", // restricción de llamadas
        "43", // llamada en espera
        "30", "31", "76", "77", // identificación (CLIP, CLIR, COLP, COLR)
        "03", "04", "042", "05", "052", // contraseña de restricciones, PIN/PIN2, PUK
    )
    private val supplementary = Regex("""^(\*\*|##|\*#|\*|#)(\d{2,3})((\*[^*#]*){0,4})#$""")
    private val ussd = Regex("""^[*#][0-9*#]*#$""")
    private val secret = Regex("""^\*#\*#(\d+)#\*#\*$""")
    private val shortNumber = Regex("""^\*\d{2,6}$""")

    fun analyze(input: String): CodeAnalysis {
        val code = input.filterNot { it == ' ' || it == '-' || it == '(' || it == ')' }
        if (code.isEmpty()) return CodeAnalysis(CodeKind.Empty, code)
        if (code.any { it !in "0123456789*#+" }) return CodeAnalysis(CodeKind.Invalid, code, CodeProblem.BadCharacters)
        if (code.none { it == '*' || it == '#' }) return CodeAnalysis(CodeKind.PhoneNumber, code)
        if (code.length > MAX_USSD) return CodeAnalysis(CodeKind.Invalid, code, CodeProblem.TooLong)
        if (secret.matches(code)) return CodeAnalysis(CodeKind.DialerSecret, code)
        if (code == "*#06#" || code == "*#07#") return CodeAnalysis(CodeKind.DeviceInfo, code)
        if (shortNumber.matches(code)) return CodeAnalysis(CodeKind.ShortNumber, code)
        supplementary.matchEntire(code)?.let { m ->
            if (m.groupValues[2] in serviceCodes) return CodeAnalysis(CodeKind.Supplementary, code)
        }
        if (ussd.matches(code) && code.length >= 3) return CodeAnalysis(CodeKind.Ussd, code)
        // «*123» sin «#» final y con más de un «*»: probablemente falta la almohadilla.
        if (code.first() == '*' || code.first() == '#') {
            return CodeAnalysis(CodeKind.Invalid, code, if (!code.endsWith('#')) CodeProblem.MissingHash else CodeProblem.Malformed)
        }
        // «+» o «#» en medio de un número: no es un código válido.
        return CodeAnalysis(CodeKind.Invalid, code, CodeProblem.Malformed)
    }

    /** ¿Lo escrito se envía como código (y no como llamada normal)? */
    fun isCode(input: String): Boolean = analyze(input).kind in setOf(
        CodeKind.Ussd, CodeKind.Supplementary, CodeKind.DialerSecret, CodeKind.DeviceInfo, CodeKind.Invalid,
    ) && input.any { it == '*' || it == '#' }

    /** «*#*#4636#*#*» → «4636» (lo que se envía a Android como código especial). */
    fun secretDigits(code: String): String? = secret.matchEntire(code)?.groupValues?.get(1)

    /**
     * ¿La respuesta USSD parece un menú que pide elegir una opción? («1. Saldo\n2. Paquetes»).
     * Esos menús solo se pueden seguir en el diálogo USSD del sistema.
     */
    fun looksLikeMenu(response: String): Boolean {
        val options = response.lines().count { Regex("""^\s*\d{1,2}\s*[.)\-:]\s*\S""").containsMatchIn(it) }
        return options >= 2
    }
}

/** Lectura de las respuestas en texto del operador. */
object UssdText {
    private val candidate = Regex("""\+?\d[\d\s\-.]{6,18}\d""")

    /**
     * Número de teléfono que aparece en una respuesta («Tu número es 99643422») en E.164, o
     * null. Solo números válidos para la numeración real (libphonenumber), no importes ni fechas.
     */
    fun phoneNumber(text: String, region: String = PhoneNumbers.DEFAULT_REGION): String? {
        for (m in candidate.findAll(text)) {
            val raw = m.value
            val before = text.getOrNull(m.range.first - 1)
            val after = text.getOrNull(m.range.last + 1)
            if (before == '/' || after == '/' || (after == '.' && text.getOrNull(m.range.last + 2)?.isDigit() == true)) continue
            PhoneNumbers.detect(raw, region)?.let { split ->
                PhoneNumbers.toE164("+" + PhoneNumbers.callingCode(split.region) + split.national, split.region)?.let { return it }
            }
            PhoneNumbers.toE164(raw, region)?.let { return it }
        }
        return null
    }
}

/**
 * Cómo se envía un USSD: con la API (Nexora recibe un único mensaje), por Telecom desde Nexora
 * (el sistema muestra el menú) o entregándolo a la app de Teléfono del fabricante ([SystemApp]),
 * que en algunos equipos (Samsung) procesa los menús por una vía interna sin el aviso de error.
 */
enum class UssdRoute { InApp, System, SystemApp }

/** Camino de ejecución elegido para un código. */
enum class CodePath {
    /** TelephonyManager.sendUssdRequest: solo respuestas de un mensaje. */
    UssdApi,
    /** Telecom (como una llamada): la red lo procesa y el sistema muestra resultado o menú. */
    Telecom,
    /** Código secreto del teléfono (*#*#…#*#*). */
    SecretCode,
    /** Restringido a apps del sistema (IMEI): solo el marcador del sistema. */
    SystemDialerOnly,
    /** Se entrega a la app de Teléfono del fabricante para que lo envíe ella. */
    SystemDialerApp,
    Invalid,
}

/**
 * Reglas de enrutado (ADR-0019), puras para poder probarlas en JVM.
 *
 * Por qué no todo va por la API USSD: en Android (GsmCdmaPhone/GsmMmiCode) una respuesta que
 * pide otra opción del usuario (un menú) deja la sesión en PENDING y la API la notifica como
 * USSD_RETURN_FAILURE sin texto; además, mientras haya una sesión abierta, cualquier otra
 * petición por la API falla al instante. El sistema sí sabe mostrar y continuar menús.
 */
object CodeRouting {
    /** Modo del código según la biblioteca: el del primer código igual; si no se conoce, sistema. */
    fun routeFor(code: String, library: List<ServiceCode>, menusViaSystemApp: Boolean = false): UssdRoute {
        val normalized = MmiClassifier.analyze(code).code
        val match = library.firstOrNull { MmiClassifier.analyze(it.code).code == normalized }
        return when {
            match?.inApp == true -> UssdRoute.InApp
            menusViaSystemApp -> UssdRoute.SystemApp
            else -> UssdRoute.System
        }
    }

    fun pathFor(kind: CodeKind, route: UssdRoute): CodePath = when (kind) {
        CodeKind.Ussd -> when (route) {
            UssdRoute.InApp -> CodePath.UssdApi
            UssdRoute.System -> CodePath.Telecom
            UssdRoute.SystemApp -> CodePath.SystemDialerApp
        }
        CodeKind.Supplementary, CodeKind.ShortNumber, CodeKind.PhoneNumber -> CodePath.Telecom
        CodeKind.DialerSecret -> CodePath.SecretCode
        CodeKind.DeviceInfo -> CodePath.SystemDialerOnly
        CodeKind.Invalid, CodeKind.Empty -> CodePath.Invalid
    }
}
