package com.forcesleep.core

import java.time.Duration
import java.time.Instant

/** Wrong-PIN counter: 5 wrong tries lock the PIN screen for 5 minutes. */
data class PinAttempts(val wrong: Int, val lockedUntil: Instant?) {
    fun isLocked(now: Instant) = lockedUntil != null && now.isBefore(lockedUntil)

    fun failed(now: Instant): PinAttempts =
        if (wrong + 1 >= MAX_WRONG) PinAttempts(0, now + LOCKOUT) else PinAttempts(wrong + 1, null)

    companion object {
        const val MAX_WRONG = 5
        val LOCKOUT: Duration = Duration.ofMinutes(5)
        val UNLOCK: Duration = Duration.ofMinutes(15)
    }
}
