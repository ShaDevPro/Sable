package app.sable.ui

import android.content.Context
import android.text.format.DateUtils
import app.sable.R
import app.sable.domain.formatDigits
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatWhen(context: Context, timestamp: Long, eastern: Boolean, locale: Locale): String {
    val zone = ZoneId.systemDefault()
    val zoned = Instant.ofEpochMilli(timestamp).atZone(zone)
    val date = zoned.toLocalDate()
    val today = java.time.LocalDate.now(zone)
    val time = DateTimeFormatter.ofPattern("HH:mm", locale).format(zoned)
    val label = formatDateLabel(context, date, today, locale)
    return formatDigits("$label · $time", eastern)
}

fun formatDayLabel(context: Context, timestamp: Long, eastern: Boolean, locale: Locale): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val today = java.time.LocalDate.now(zone)
    return formatDigits(formatDateLabel(context, date, today, locale), eastern)
}

fun formatInboxTime(context: Context, timestamp: Long, eastern: Boolean, locale: Locale): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val today = java.time.LocalDate.now(zone)
    return when {
        date == today -> formatClock(timestamp, eastern, locale)
        date == today.minusDays(1) -> context.getString(R.string.yesterday)
        date.year == today.year -> formatDigits(DateTimeFormatter.ofPattern("d MMM", locale).format(date), eastern)
        else -> formatDigits(DateTimeFormatter.ofPattern("dd/MM/yy", locale).format(date), eastern)
    }
}

private fun formatDateLabel(
    context: Context,
    date: java.time.LocalDate,
    today: java.time.LocalDate,
    locale: Locale,
): String = when {
    date == today -> context.getString(R.string.today)
    date == today.minusDays(1) -> context.getString(R.string.yesterday)
    date.year == today.year -> DateTimeFormatter.ofPattern("d MMM", locale).format(date)
    else -> DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(date)
}

fun formatClock(timestamp: Long, eastern: Boolean, locale: Locale): String {
    val time = DateTimeFormatter.ofPattern("HH:mm", locale).format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))
    return formatDigits(time, eastern)
}

fun relative(timestamp: Long): String = DateUtils.getRelativeTimeSpanString(timestamp).toString()
