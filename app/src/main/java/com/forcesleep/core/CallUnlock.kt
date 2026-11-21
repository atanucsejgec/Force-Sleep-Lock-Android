package com.forcesleep.core

import java.time.Duration
import java.time.Instant

/** One finished outgoing phone call. [rang] = dial-to-hang-up time. */
data class CallRecord(val number: String, val endedAt: Instant, val rang: Duration, val answered: Boolean)

/** Unlock by calling a trusted person: 1 answered call, or 3 unanswered calls that rang ≥ 15 s. */
object CallUnlock {
    val TRUSTED = listOf("1111111111", "2222222222", "3333333333")
    const val MISSED_NEEDED = 3
    val MIN_RING: Duration = Duration.ofSeconds(15)
    val LENGTH: Duration = Duration.ofMinutes(30)

    /** Compares the last 10 digits, so +91 / leading 0 / spaces don't matter. */
    fun isTrusted(number: String): Boolean {
        val digits = number.filter { it.isDigit() }
        if (digits.length < 10) return false
        return digits.takeLast(10) in TRUSTED
    }

    private fun relevant(records: List<CallRecord>, since: Instant) =
        records.filter { it.endedAt.isAfter(since) && isTrusted(it.number) }

    fun missedCount(records: List<CallRecord>, since: Instant): Int =
        relevant(records, since).count { !it.answered && it.rang >= MIN_RING }

    fun earned(records: List<CallRecord>, since: Instant): Boolean {
        val r = relevant(records, since)
        return r.any { it.answered } || missedCount(records, since) >= MISSED_NEEDED
    }
}
