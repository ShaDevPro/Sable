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
    val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val today = java.time.LocalDate.now(zone)
    val time = DateTimeFormatter.ofPattern("HH:mm", locale).format(Instant.ofEpochMilli(timestamp).atZone(zone))
    val label = when (date) {
        today -> context.getString(R.string.today)
        today.minusDays(1) -> context.getString(R.string.yesterday)
        else -> DateTimeFormatter.ofPattern("d MMM", locale).format(date)
    }
    return formatDigits("$label · $time", eastern)
}

fun formatClock(timestamp: Long, eastern: Boolean, locale: Locale): String {
    val time = DateTimeFormatter.ofPattern("HH:mm", locale).format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))
    return formatDigits(time, eastern)
}

fun relative(timestamp: Long): String = DateUtils.getRelativeTimeSpanString(timestamp).toString()
