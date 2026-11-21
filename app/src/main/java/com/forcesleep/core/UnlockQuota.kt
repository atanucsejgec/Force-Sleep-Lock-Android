package com.forcesleep.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

object UnlockQuota {
    const val MAX_PER_WEEK = 2
    val WAIT: Duration = Duration.ofMinutes(10)
    val UNLOCK: Duration = Duration.ofMinutes(10)

    /** Monday 00:00 of the week containing [now]. */
    fun weekStart(now: LocalDateTime): LocalDateTime =
        now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay()

    fun unlocksLeft(log: List<LocalDateTime>, now: LocalDateTime): Int {
        val start = weekStart(now)
        val used = log.count { !it.isBefore(start) && !it.isAfter(now) }
        return (MAX_PER_WEEK - used).coerceAtLeast(0)
    }
}
