package com.forcesleep.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Payment apps refuse to run while a sideloaded accessibility service is on, so the owner can
 * switch the blocker off for 5 minutes to pay — day or night. While it runs, only payment apps
 * (plus Phone/WhatsApp/home/SMS) may be opened; anything else ends it (PaymentWatchService).
 */
object PaymentMode {
    val LENGTH: Duration = Duration.ofMinutes(5)

    /** When payment mode started at [now] ends. [unlockUntil] is kept for callers; it no longer shortens it. */
    @Suppress("UNUSED_PARAMETER")
    fun endsAt(now: LocalDateTime, zone: ZoneId, unlockUntil: Instant?): Instant? =
        now.atZone(zone).toInstant() + LENGTH
}
