package de.jaahu.mail.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)
private val weekdayFmt = DateTimeFormatter.ofPattern("EE", Locale.GERMAN)
private val shortDateFmt = DateTimeFormatter.ofPattern("dd.MM.yy", Locale.GERMAN)
private val fullFmt = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy 'um' HH:mm", Locale.GERMAN)

actual fun formatListDate(millis: Long): String {
    if (millis <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val dt = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val days = ChronoUnit.DAYS.between(dt.toLocalDate(), today)
    return when {
        days <= 0L -> dt.format(timeFmt)
        days == 1L -> "Gestern"
        days < 7L -> dt.format(weekdayFmt).trimEnd('.') + "."
        else -> dt.format(shortDateFmt)
    }
}

actual fun formatFullDate(millis: Long): String {
    if (millis <= 0L) return ""
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(fullFmt)
}

actual fun newId(): String = UUID.randomUUID().toString()
