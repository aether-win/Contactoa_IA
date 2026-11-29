package app.vinculo.feature.messaging.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private val zone: ZoneId get() = ZoneId.systemDefault()

internal fun localDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

/** Hora corta (14:05 / 2:05 p. m. según el idioma). */
internal fun formatTime(millis: Long, locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
        .format(Instant.ofEpochMilli(millis).atZone(zone))

/** Para la lista: hoy → hora; esta semana → día; este año → "12 may"; antes → fecha corta. */
internal fun formatListDate(millis: Long, locale: Locale = Locale.getDefault()): String {
    val date = localDate(millis)
    val today = LocalDate.now(zone)
    return when {
        date == today -> formatTime(millis, locale)
        date.isAfter(today.minusDays(7)) -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        date.year == today.year -> DateTimeFormatter.ofPattern("d MMM", locale).format(date)
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale).format(date)
    }
}

/** Separador de días en el chat. Devuelve null para "hoy"/"ayer" (los resuelve la UI con textos). */
internal fun formatDayHeader(date: LocalDate, locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(date)
        .replaceFirstChar { it.titlecase(locale) }
