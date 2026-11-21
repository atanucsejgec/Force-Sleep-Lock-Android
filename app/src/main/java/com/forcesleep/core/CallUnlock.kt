package com.forcesleep.core

import java.time.Duration
import java.time.Instant

/** One finished outgoing phone call. [rang] = dial-to-hang-up time. */
data class CallRecord(val number: String, val endedAt: Instant, val rang: Duration, val answered: Boolean)

/** A trusted contact added by the owner; it only counts 24 h after being added. */
data class TrustedNumber(val digits: String, val addedAt: Instant) {
    fun isActiveAt(t: Instant): Boolean = !t.isBefore(addedAt + ACTIVATION_DELAY)

    companion object {
        val ACTIVATION_DELAY: Duration = Duration.ofHours(24)

        /** Last 10 digits, so +91 / leading 0 / spaces don't matter; null if too short. */
        fun normalize(raw: String): String? = raw.filter { it.isDigit() }.takeIf { it.length >= 10 }?.takeLast(10)
    }
}

/** Unlock by calling a trusted person: 1 answered call, or 3 unanswered calls that rang ≥ 15 s. */
object CallUnlock {
    const val MISSED_NEEDED = 3
    val MIN_RING: Duration = Duration.ofSeconds(15)
    val LENGTH: Duration = Duration.ofMinutes(30)

    /** Calls after [since] to a number that was already active when the call ended. */
    private fun relevant(records: List<CallRecord>, since: Instant, trusted: List<TrustedNumber>) =
        records.filter { r ->
            val d = TrustedNumber.normalize(r.number) ?: return@filter false
            r.endedAt.isAfter(since) && trusted.any { it.digits == d && it.isActiveAt(r.endedAt) }
        }

    fun missedCount(records: List<CallRecord>, since: Instant, trusted: List<TrustedNumber>): Int =
        relevant(records, since, trusted).count { !it.answered && it.rang >= MIN_RING }

    fun earned(records: List<CallRecord>, since: Instant, trusted: List<TrustedNumber>): Boolean =
        relevant(records, since, trusted).any { it.answered } || missedCount(records, since, trusted) >= MISSED_NEEDED
}
