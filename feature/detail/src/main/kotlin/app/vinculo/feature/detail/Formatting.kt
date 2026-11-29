package app.vinculo.feature.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.vinculo.core.model.FieldLabel
import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
internal fun labelText(label: FieldLabel): String = when (label) {
    FieldLabel.Mobile -> stringResource(R.string.label_mobile)
    FieldLabel.Home -> stringResource(R.string.label_home)
    FieldLabel.Work -> stringResource(R.string.label_work)
    FieldLabel.Main -> stringResource(R.string.label_main)
    FieldLabel.Fax -> stringResource(R.string.label_fax)
    FieldLabel.Birthday -> stringResource(R.string.label_birthday)
    FieldLabel.Anniversary -> stringResource(R.string.label_anniversary)
    FieldLabel.Other -> stringResource(R.string.label_other)
    is FieldLabel.Custom -> label.text
}

/**
 * Las fechas del proveedor llegan como "1990-05-12" o, sin año, "--05-12".
 * Devuelve la fecha legible en el idioma del dispositivo o el texto original si no se reconoce.
 */
internal fun formatEventDate(raw: String, locale: Locale = Locale.getDefault()): String =
    runCatching {
        if (raw.startsWith("--")) {
            val md = MonthDay.parse(raw)
            val pattern = if (locale.language == "es") "d 'de' MMMM" else "MMMM d"
            DateTimeFormatter.ofPattern(pattern, locale).format(md)
        } else {
            val date = LocalDate.parse(raw.take(10))
            DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(date)
        }
    }.getOrDefault(raw)
