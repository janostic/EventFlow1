package com.eventflow.app.utils

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Timezone policy (BR-25): every moment is stored as an [Instant] (UTC), which
 * becomes a Firestore Timestamp in Phase 2. All input and display uses
 * Philippine time, [ZONE] (UTC+8), regardless of the phone's own timezone.
 */
object DateTimeUtils {

    val ZONE: ZoneId = ZoneId.of("Asia/Manila")

    private val dateTimeFormat = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy · h:mm a", Locale.ENGLISH)
    private val dateFormat = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)
    private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val shortFormat = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.ENGLISH)

    fun formatDateTime(instant: Instant): String = dateTimeFormat.format(instant.atZone(ZONE))

    fun formatShort(instant: Instant): String = shortFormat.format(instant.atZone(ZONE))

    /** "Sat, Mar 12, 2027 · 9:00 AM – 4:00 PM", or two full date-times if the days differ. */
    fun formatRange(start: Instant, end: Instant): String {
        val s = start.atZone(ZONE)
        val e = end.atZone(ZONE)
        return if (s.toLocalDate() == e.toLocalDate()) {
            "${dateFormat.format(s)} · ${timeFormat.format(s)} – ${timeFormat.format(e)}"
        } else {
            "${dateTimeFormat.format(s)} – ${dateTimeFormat.format(e)}"
        }
    }

    /**
     * Combines the value from MaterialDatePicker (UTC midnight of the chosen day)
     * with a picked hour and minute, interpreted in Philippine time.
     */
    fun combine(pickerDateUtcMillis: Long, hour: Int, minute: Int): Instant =
        Instant.ofEpochMilli(pickerDateUtcMillis)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()
            .atTime(hour, minute)
            .atZone(ZONE)
            .toInstant()

    /** The MaterialDatePicker selection (UTC midnight) for the Philippine date of [instant]. */
    fun toPickerDateMillis(instant: Instant): Long =
        instant.atZone(ZONE).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun hourOf(instant: Instant): Int = instant.atZone(ZONE).hour

    fun minuteOf(instant: Instant): Int = instant.atZone(ZONE).minute
}
