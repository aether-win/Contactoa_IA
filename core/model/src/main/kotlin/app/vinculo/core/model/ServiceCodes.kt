package app.vinculo.core.model

/** Categorías del panel «Códigos» (en este orden). */
enum class CodeCategory {
    Number, Balance, Data, Packages, Recharge, PhoneServices, Voicemail, Support, Finance, Custom,
}

/** Iconos que se pueden elegir para un código (la interfaz los traduce a su icono). */
enum class CodeIcon {
    Number, Balance, Data, Package, Recharge, Forward, Waiting, CallerId, Support, Money, Info, Voicemail, Star, Code,
}

/** Colores de la paleta de Nexora para los códigos (índices estables para guardar). */
enum class CodeColor { Indigo, Lavender, Teal, Green, Amber, Coral, Rose, Slate }

/**
 * Un código de operador o de servicio telefónico.
 * [library] es la biblioteca a la que pertenece («tigo_hn», «claro_hn», «gsm», «personal»).
 * Los [builtIn] vienen con Nexora; [source] dice de dónde se verificó.
 */
data class ServiceCode(
    val id: String,
    val library: String,
    val category: CodeCategory,
    val name: String,
    val description: String,
    val code: String,
    val icon: CodeIcon,
    val color: CodeColor,
    val favorite: Boolean = false,
    val hidden: Boolean = false,
    val builtIn: Boolean = false,
    val source: String = "",
    /**
     * true = el operador contesta con un único mensaje (p. ej. «Tu número es…») y Nexora puede
     * pedirlo con la API USSD y mostrarlo. false (por defecto) = se envía por el sistema, que
     * es el único que puede mostrar y continuar menús interactivos (ADR-0019).
     */
    val inApp: Boolean = false,
)

/** Operador móvil identificado. [library] = biblioteca de códigos (null si no hay). */
data class Operator(
    val key: String,
    val name: String,
    val countryIso: String,
    val mcc: String,
    val mncs: Set<String>,
    val library: String?,
)

/**
 * Identificación del operador de una SIM por MCC/MNC (lo que da Android de la suscripción),
 * con el nombre del operador como respaldo. MCC/MNC de Honduras: 708-001/01 Claro,
 * 708-002/02 Tigo, 708-030 Hondutel, 708-040 Digicel (fuente: tablas MCC/MNC públicas).
 */
object OperatorRegistry {
    const val TIGO_HN = "tigo_hn"
    const val CLARO_HN = "claro_hn"
    const val GSM = "gsm"
    const val PERSONAL = "personal"

    val operators: List<Operator> = listOf(
        Operator(TIGO_HN, "Tigo", "HN", "708", setOf("2", "02", "002"), TIGO_HN),
        Operator(CLARO_HN, "Claro", "HN", "708", setOf("1", "01", "001"), CLARO_HN),
        Operator("hondutel_hn", "Hondutel", "HN", "708", setOf("30", "030"), null),
        Operator("digicel_hn", "Digicel", "HN", "708", setOf("40", "040"), null),
    )

    fun byKey(key: String?): Operator? = operators.firstOrNull { it.key == key }

    /**
     * [mcc]/[mnc] de la suscripción (pueden faltar); [carrierName] el nombre que muestra
     * Android («TIGO», «Claro HN»…); [countryIso] el país de la SIM.
     */
    fun identify(mcc: String?, mnc: String?, carrierName: String?, countryIso: String?): Operator? {
        val cleanMcc = mcc?.trim().orEmpty()
        val cleanMnc = mnc?.trim().orEmpty()
        if (cleanMcc.isNotEmpty() && cleanMnc.isNotEmpty()) {
            operators.firstOrNull { it.mcc == cleanMcc && cleanMnc in it.mncs }?.let { return it }
            // MCC conocido pero MNC desconocido: no se adivina por nombre de otro país.
            if (operators.none { it.mcc == cleanMcc }) return null
        }
        val name = carrierName?.lowercase().orEmpty()
        val country = countryIso?.uppercase()
        val sameCountry = { op: Operator -> country.isNullOrBlank() || country == op.countryIso || cleanMcc == op.mcc }
        return operators.firstOrNull { op -> sameCountry(op) && name.contains(op.name.lowercase()) }
    }

    /** Nombre visible de una biblioteca. */
    fun libraryName(key: String): String = when (key) {
        TIGO_HN -> "Tigo Honduras"
        CLARO_HN -> "Claro Honduras"
        GSM -> "Servicios GSM (todas las redes)"
        PERSONAL -> "Mis códigos"
        else -> key
    }

    val libraries: List<String> = listOf(TIGO_HN, CLARO_HN, GSM, PERSONAL)
}

/**
 * Códigos que vienen con Nexora. Solo se incluyen los verificados en fuentes públicas
 * (ver docs/adr/ADR-0018). No se incluyen códigos de otros países ni sin confirmar.
 * Los de «gsm» son los servicios suplementarios estándar de 3GPP TS 22.030 (desvíos,
 * llamada en espera, identificación); que funcionen depende del operador.
 */
object BuiltInCodes {
    private fun c(
        id: String, lib: String, cat: CodeCategory, name: String, desc: String, code: String,
        icon: CodeIcon, color: CodeColor, src: String, fav: Boolean = false, inApp: Boolean = false,
    ) = ServiceCode(id, lib, cat, name, desc, code, icon, color, favorite = fav, builtIn = true, source = src, inApp = inApp)

    val all: List<ServiceCode> = listOf(
        // Tigo Honduras
        c("tigo_numero", OperatorRegistry.TIGO_HN, CodeCategory.Number, "Mi número", "Muestra el número de esta SIM", "*594#",
            CodeIcon.Number, CodeColor.Indigo, "tunota.com (2025), phonetravelwiz.com", fav = true, inApp = true),
        c("tigo_numero_alt", OperatorRegistry.TIGO_HN, CodeCategory.Number, "Mi número (alternativo)", "Otra forma de consultar el número", "#594#",
            CodeIcon.Number, CodeColor.Lavender, "phonetravelwiz.com", inApp = true),
        // Menú USSD interactivo de la billetera: siempre por el sistema (se responde con opciones).
        c("tigo_money", OperatorRegistry.TIGO_HN, CodeCategory.Finance, "Tigo Money", "Menú de tu billetera Tigo Money", "*555#",
            CodeIcon.Money, CodeColor.Teal, "ayuda.tigo.com.hn (Centro de ayuda de Tigo Honduras)", fav = true),
        c("tigo_saldo", OperatorRegistry.TIGO_HN, CodeCategory.Balance, "Saldo", "Consulta el saldo de la línea", "#123#",
            CodeIcon.Balance, CodeColor.Green, "ding.com, bossrevolution.com", fav = true),
        c("tigo_atencion", OperatorRegistry.TIGO_HN, CodeCategory.Support, "Atención al cliente", "Llama al servicio al cliente de Tigo", "*611",
            CodeIcon.Support, CodeColor.Teal, "ding.com, bossrevolution.com, tunota.com"),
        // Claro Honduras
        c("claro_numero", OperatorRegistry.CLARO_HN, CodeCategory.Number, "Mi número", "Muestra el número de esta SIM", "*129#",
            CodeIcon.Number, CodeColor.Indigo, "tunota.com (2025)", fav = true, inApp = true),
        c("claro_saldo", OperatorRegistry.CLARO_HN, CodeCategory.Balance, "Saldo", "Consulta el saldo de la línea", "*120#",
            CodeIcon.Balance, CodeColor.Coral, "bossrevolution.com", fav = true),
        // Servicios suplementarios GSM (3GPP TS 22.030), en cualquier operador que los ofrezca.
        c("gsm_desvios", OperatorRegistry.GSM, CodeCategory.PhoneServices, "Estado de los desvíos", "Indica si las llamadas se desvían siempre", "*#21#",
            CodeIcon.Forward, CodeColor.Slate, "3GPP TS 22.030"),
        c("gsm_desvio_ocupado", OperatorRegistry.GSM, CodeCategory.PhoneServices, "Desvío si está ocupado", "Estado del desvío cuando comunicas", "*#67#",
            CodeIcon.Forward, CodeColor.Slate, "3GPP TS 22.030"),
        c("gsm_desvio_no_contesta", OperatorRegistry.GSM, CodeCategory.PhoneServices, "Desvío si no contestas", "Estado del desvío sin respuesta", "*#61#",
            CodeIcon.Forward, CodeColor.Slate, "3GPP TS 22.030"),
        c("gsm_desvio_sin_cobertura", OperatorRegistry.GSM, CodeCategory.PhoneServices, "Desvío sin cobertura", "Estado del desvío si el teléfono no está disponible", "*#62#",
            CodeIcon.Forward, CodeColor.Slate, "3GPP TS 22.030"),
        c("gsm_quitar_desvios", OperatorRegistry.GSM, CodeCategory.PhoneServices, "Quitar todos los desvíos", "Desactiva todos los desvíos de llamada", "##002#",
            CodeIcon.Forward, CodeColor.Rose, "3GPP TS 22.030"),
        c("gsm_espera", OperatorRegistry.GSM, CodeCategory.PhoneServices, "Estado de llamada en espera", "Indica si la llamada en espera está activada", "*#43#",
            CodeIcon.Waiting, CodeColor.Amber, "3GPP TS 22.030"),
        c("gsm_id", OperatorRegistry.GSM, CodeCategory.PhoneServices, "Estado de mostrar mi número", "Indica si tu número se muestra al llamar", "*#31#",
            CodeIcon.CallerId, CodeColor.Lavender, "3GPP TS 22.030"),
    )

    fun of(library: String): List<ServiceCode> = all.filter { it.library == library }
}

/**
 * Guardado de la biblioteca en texto plano (sin dependencias): un código por línea, campos
 * separados por U+001F. Los textos no pueden contener esos separadores (se sustituyen).
 */
object ServiceCodeFormat {
    private const val FIELD = '\u001F'
    private const val VERSION = "v1"

    private fun clean(s: String) = s.replace(FIELD, ' ').replace('\n', ' ').replace('\r', ' ')

    fun encode(codes: List<ServiceCode>, deletedBuiltIns: Set<String>): String = buildString {
        append(VERSION).append(FIELD).append(deletedBuiltIns.joinToString(",")).append('\n')
        codes.forEach { c ->
            append(
                listOf(
                    c.id, c.library, c.category.name, c.name, c.description, c.code, c.icon.name, c.color.name,
                    c.favorite.toString(), c.hidden.toString(), c.builtIn.toString(), c.source, c.inApp.toString(),
                ).joinToString(FIELD.toString(), transform = ::clean),
            ).append('\n')
        }
    }

    /** Devuelve los códigos y los integrados que el usuario borró; null si el texto no es válido. */
    fun decode(text: String): Pair<List<ServiceCode>, Set<String>>? {
        val lines = text.lines().filter(String::isNotEmpty)
        val header = lines.firstOrNull()?.split(FIELD) ?: return null
        if (header.firstOrNull() != VERSION) return null
        val deleted = header.getOrNull(1).orEmpty().split(',').filter(String::isNotBlank).toSet()
        val codes = lines.drop(1).mapNotNull { line ->
            val f = line.split(FIELD)
            if (f.size < 12) return@mapNotNull null
            runCatching {
                ServiceCode(
                    id = f[0], library = f[1], category = CodeCategory.valueOf(f[2]), name = f[3], description = f[4], code = f[5],
                    icon = CodeIcon.valueOf(f[6]), color = CodeColor.valueOf(f[7]),
                    favorite = f[8].toBoolean(), hidden = f[9].toBoolean(), builtIn = f[10].toBoolean(), source = f[11],
                    // Guardados antes del campo 13: los integrados toman el modo de su versión actual.
                    inApp = f.getOrNull(12)?.toBoolean() ?: BuiltInCodes.all.firstOrNull { it.id == f[0] }?.inApp ?: false,
                )
            }.getOrNull()
        }
        return codes to deleted
    }

    /**
     * Une lo guardado con los integrados actuales: añade los integrados nuevos (de una versión
     * más reciente de Nexora) que el usuario no haya borrado, sin tocar sus cambios.
     */
    fun merge(saved: List<ServiceCode>, deletedBuiltIns: Set<String>, builtIns: List<ServiceCode> = BuiltInCodes.all): List<ServiceCode> {
        val ids = saved.map { it.id }.toSet()
        return saved + builtIns.filter { it.id !in ids && it.id !in deletedBuiltIns }
    }
}
