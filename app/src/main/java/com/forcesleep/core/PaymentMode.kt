package com.forcesleep.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Payment apps refuse to run while a sideloaded accessibility service is on, so the owner can
 * switch the blocker off briefly to pay. It never reaches into block hours unless already unlocked.
 */
object PaymentMode {
    val LENGTH: Duration = Duration.ofMinutes(5)

    /** When payment mode started at [now] must end, or null if it is not allowed right now. */
    fun endsAt(now: LocalDateTime, zone: ZoneId, unlockUntil: Instant?): Instant? {
        val nowI = now.atZone(zone).toInstant()
        val full = nowI + LENGTH
        return if (Schedule.isBlockTime(now)) {
            if (unlockUntil == null || !nowI.isBefore(unlockUntil)) null else minOf(full, unlockUntil)
        } else {
            minOf(full, Schedule.nextBlockStart(now).atZone(zone).toInstant())
        }
    }
}
