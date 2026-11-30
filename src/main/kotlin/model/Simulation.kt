package model

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Input checks for the locale, time zone, date and battery simulation; they also keep odd text out of shell commands. */
object Simulation {
    const val DATE_PATTERN = "yyyy-MM-dd HH:mm"
    val localePresets = listOf("en-US", "fr-FR", "de-DE", "ja-JP", "he-IL", "ar-EG")
    val timeZonePresets = listOf("UTC", "America/New_York", "Europe/Paris", "Asia/Tokyo")
    val batteryPresets = listOf(5, 15, 50, 100)

    private val localeRegex = Regex("^[a-z]{2,3}(-[A-Za-z0-9]{2,8}){0,2}$")
    private val timeZoneRegex = Regex("^[A-Za-z0-9_+\\-]+(/[A-Za-z0-9_+\\-]+){0,2}$")
    private val dateFormat = DateTimeFormatter.ofPattern(DATE_PATTERN)

    fun isValidLocale(tag: String) = localeRegex.matches(tag)

    fun isValidTimeZone(id: String) = timeZoneRegex.matches(id)

    /** The text read in [zone] (the computer's zone by default) as epoch milliseconds, or null when it is not a date. */
    fun parseDate(text: String, zone: ZoneId = ZoneId.systemDefault()): Long? = try {
        LocalDateTime.parse(text.trim(), dateFormat).atZone(zone).toInstant().toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }

    fun parseBatteryLevel(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 0..100 }
}
