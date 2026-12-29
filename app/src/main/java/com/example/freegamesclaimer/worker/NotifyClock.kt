package com.example.freegamesclaimer.worker

import java.time.Duration
import java.time.ZonedDateTime

object NotifyClock {
    fun millisUntil(hour: Int, minute: Int, now: ZonedDateTime = ZonedDateTime.now()): Long {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        var next = now.withHour(safeHour).withMinute(safeMinute).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next).toMillis().coerceAtLeast(60_000L)
    }
}
