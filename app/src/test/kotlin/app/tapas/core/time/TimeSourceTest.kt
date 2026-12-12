package app.tapas.core.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class FixedTimeSource(var instant: Instant, var zoneId: ZoneId) : TimeSource {
    override fun now(): Instant = instant
    override fun zone(): ZoneId = zoneId
}

class TimeSourceTest {
    private val london = ZoneId.of("Europe/London")
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val newYork = ZoneId.of("America/New_York")

    private fun at(local: String, zone: ZoneId): Instant = LocalDateTime.parse(local).atZone(zone).toInstant()

    @Test fun todayFlipsExactlyAtLocalMidnight() {
        val clock = FixedTimeSource(at("2026-03-04T23:59:59", london), london)
        assertEquals(LocalDate.of(2026, 3, 4), clock.today())
        clock.instant = clock.instant.plusSeconds(1)
        assertEquals(LocalDate.of(2026, 3, 5), clock.today())
    }

    @Test fun sameInstantIsADifferentDateInAnotherZone() {
        // 20:00 in London is already 05:00 the next day in Tokyo.
        val instant = at("2026-03-04T20:00", london)
        assertEquals(LocalDate.of(2026, 3, 4), FixedTimeSource(instant, london).today())
        assertEquals(LocalDate.of(2026, 3, 5), FixedTimeSource(instant, tokyo).today())
    }

    @Test fun changingTimezoneMovesTodayWithoutTouchingTheClock() {
        val clock = FixedTimeSource(at("2026-03-05T06:00", tokyo), tokyo)
        assertEquals(LocalDate.of(2026, 3, 5), clock.today())
        clock.zoneId = london // land in London: it's still the evening of the 4th
        assertEquals(LocalDate.of(2026, 3, 4), clock.today())
    }

    @Test fun nextMidnightOnAnOrdinaryDay() {
        val now = at("2026-03-04T15:30", london)
        assertEquals(LocalDateTime.parse("2026-03-05T00:00"), nextMidnight(now, london).toLocalDateTime())
    }

    @Test fun dstSpringForwardDayStillChangesDateAtMidnight() {
        // New York springs forward at 02:00 on 8 March 2026; midnight itself exists.
        val now = at("2026-03-07T22:00", newYork)
        val next = nextMidnight(now, newYork)
        assertEquals(LocalDateTime.parse("2026-03-08T00:00"), next.toLocalDateTime())
        // And the day after is only 23 hours long, but still one date step.
        val after = nextMidnight(next.toInstant(), newYork)
        assertEquals(LocalDate.of(2026, 3, 9), after.toLocalDate())
        assertEquals(23 * 3600L, after.toEpochSecond() - next.toEpochSecond())
    }

    @Test fun zoneWhereMidnightIsSkippedStartsTheDayAtOne() {
        // São Paulo jumped from 00:00 to 01:00 on 4 November 2018.
        val saoPaulo = ZoneId.of("America/Sao_Paulo")
        val now = at("2018-11-03T23:30", saoPaulo)
        assertEquals(LocalDateTime.parse("2018-11-04T01:00"), nextMidnight(now, saoPaulo).toLocalDateTime())
    }
}
