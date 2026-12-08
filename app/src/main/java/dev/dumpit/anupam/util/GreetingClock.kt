package dev.dumpit.anupam.util

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GreetingClock @Inject constructor() {

    fun currentGreeting(now: ZonedDateTime = ZonedDateTime.now()): String {
        return when (now.hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late night capture"
        }
    }

    fun formattedDate(now: ZonedDateTime = ZonedDateTime.now()): String {
        val formatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
        return now.format(formatter)
    }

    fun endOfTodayMillis(now: ZonedDateTime = ZonedDateTime.now()): Long {
        return now.toLocalDate()
            .plusDays(1)
            .atStartOfDay(now.zone)
            .toInstant()
            .toEpochMilli() - 1L
    }

    fun formatShortTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val dateTime = Instant.ofEpochMilli(epochMillis).atZone(zone)
        val formatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        return dateTime.format(formatter)
    }

    fun formatShortDateTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val dateTime = Instant.ofEpochMilli(epochMillis).atZone(zone)
        val formatter = DateTimeFormatter.ofPattern("MMM d · h:mm a", Locale.getDefault())
        return dateTime.format(formatter)
    }
}
