package com.forcesleep.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Payment apps refuse to run while a sideloaded accessibility service is on, so the owner can
 * switch the blocker off for 5 minutes to pay — day or night. Opening a payment app does it by itself,
 * for 3 minutes. While it runs, only payment apps
 * (plus Phone/WhatsApp/home/SMS) may be opened; anything else ends it (PaymentWatchService).
 */
object PaymentMode {
    /** Started with the button. */
    val LENGTH: Duration = Duration.ofMinutes(5)

    /** Started by opening a payment app. */
    val AUTO_LENGTH: Duration = Duration.ofMinutes(3)

    /** Saved as the end time when the pause is over but only the owner can switch the blocker back on. */
    val OVER: Instant = Instant.EPOCH

    /** When payment mode started at [now] ends. [unlockUntil] is kept for callers; it no longer shortens it. */
    @Suppress("UNUSED_PARAMETER")
    fun endsAt(now: LocalDateTime, zone: ZoneId, unlockUntil: Instant?, length: Duration = LENGTH): Instant? =
        now.atZone(zone).toInstant() + length
}
