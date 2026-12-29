package com.example.freegamesclaimer.worker

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class NotifyClockTest {
    private val zone = ZoneId.of("America/New_York")

    @Test
    fun waitsUntilLaterToday() {
        val now = ZonedDateTime.of(2026, 12, 28, 7, 15, 0, 0, zone)
        assertEquals(45 * 60_000L, NotifyClock.millisUntil(8, 0, now))
    }

    @Test
    fun rollsToTomorrowAfterTheTimeHasPassed() {
        val now = ZonedDateTime.of(2026, 12, 28, 9, 5, 0, 0, zone)
        assertEquals((22 * 60 + 55) * 60_000L, NotifyClock.millisUntil(8, 0, now))
    }
}
