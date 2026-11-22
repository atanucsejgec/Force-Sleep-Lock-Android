package com.forcesleep.core

import java.time.LocalDateTime
import java.time.LocalTime

/** Nightly block window: [START, END) in device local time, crossing midnight. */
object Schedule {
    val START: LocalTime = LocalTime.of(23, 30)
    val END: LocalTime = LocalTime.of(4, 0)

    fun isBlockTime(now: LocalDateTime): Boolean {
        val t = now.toLocalTime()
        return !t.isBefore(START) || t.isBefore(END)
    }

    /** The next 04:00 at or after [now]. */
    fun blockEndsAt(now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate().atTime(END)
        return if (now.isAfter(today)) today.plusDays(1) else today
    }

    /** The most recent 23:30 at or before [now] — the start of tonight's block. */
    fun blockStartedAt(now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate().atTime(START)
        return if (now.isBefore(today)) today.minusDays(1) else today
    }

    /** The next 23:30 at or after [now]. */
    fun nextBlockStart(now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate().atTime(START)
        return if (now.isAfter(today)) today.plusDays(1) else today
    }
}
