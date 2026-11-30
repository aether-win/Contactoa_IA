package app.vinculo.core.model

/** De dónde sale el número que se muestra para una SIM. */
enum class NumberOrigin {
    /** Escrito o corregido a mano por el usuario. */
    Manual,
    /** Leído en la respuesta del operador (código USSD) y confirmado por el usuario. */
    Operator,
    /** Guardado en la propia SIM y leído por Android (no confirmado por el usuario). */
    Sim,
}

/** Número que se muestra para una SIM. [simReports]: lo que dice la SIM si no coincide. */
data class ShownNumber(val number: String, val origin: NumberOrigin, val simReports: String? = null)

/** Resultado de validar un número escrito a mano. */
sealed interface NumberInput {
    data object Empty : NumberInput
    data object Invalid : NumberInput
    data object TooShort : NumberInput
    data object TooLong : NumberInput
    /** [e164] para guardar; [region] ISO del país detectado. */
    data class Valid(val e164: String, val region: String) : NumberInput
}

/** Reglas de «Mis números», puras para probarlas en JVM. */
object SimNumbers {
    /**
     * Lo guardado por el usuario (a mano o confirmado del operador) manda sobre lo que lee
     * Android de la SIM: así una lectura incorrecta de la SIM nunca pisa una corrección manual.
     * Si ambos existen y no coinciden, se informa de lo que dice la SIM.
     */
    fun resolve(saved: String?, savedOrigin: NumberOrigin?, fromSim: String?): ShownNumber? {
        val s = saved?.takeIf(String::isNotBlank)
        val sim = fromSim?.takeIf(String::isNotBlank)
        return when {
            s != null -> ShownNumber(
                s,
                savedOrigin?.takeIf { it != NumberOrigin.Sim } ?: NumberOrigin.Manual,
                sim?.takeUnless { PhoneNumbers.same(it, s) || it == s },
            )
            sim != null -> ShownNumber(sim, NumberOrigin.Sim)
            else -> null
        }
    }

    /**
     * Valida un número escrito: con «+» o «00» se detecta el país; si no, se toma como número
     * nacional de [defaultRegion] (Honduras por defecto, o el país de la SIM).
     */
    fun parseInput(text: String, defaultRegion: String = PhoneNumbers.DEFAULT_REGION): NumberInput {
        val trimmed = text.trim()
        if (trimmed.none(Char::isDigit)) return NumberInput.Empty
        val split = PhoneNumbers.detect(trimmed, defaultRegion)
        val region = split?.region ?: defaultRegion
        val national = split?.national ?: trimmed.filter(Char::isDigit)
        return when (val v = PhoneNumbers.validate(region, national)) {
            is PhoneValidation.Valid -> NumberInput.Valid(v.e164, region)
            PhoneValidation.TooShort -> NumberInput.TooShort
            PhoneValidation.TooLong -> NumberInput.TooLong
            PhoneValidation.Empty -> NumberInput.Empty
            else -> NumberInput.Invalid
        }
    }
}
