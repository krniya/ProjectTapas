package app.tapas.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The single source of "now" for the whole app. Everything that needs the date asks this,
 * so tests can pin the clock and the timezone (SPEC §5.3).
 */
interface TimeSource {
    fun now(): Instant
    fun zone(): ZoneId

    /** The local calendar date right now, in the device's current timezone. */
    fun today(): LocalDate = LocalDate.ofInstant(now(), zone())
}

object SystemTimeSource : TimeSource {
    override fun now(): Instant = Instant.now()
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

/**
 * The instant the local date next changes. Uses [LocalDate.atStartOfDay] so a zone whose
 * DST jump skips midnight (the day starts at 01:00) is handled correctly.
 */
fun nextMidnight(now: Instant, zone: ZoneId): ZonedDateTime =
    LocalDate.ofInstant(now, zone).plusDays(1).atStartOfDay(zone)
