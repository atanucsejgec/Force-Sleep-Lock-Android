package com.forcesleep.core

import java.time.Duration
import java.time.Instant

val DISABLE_DELAY: Duration = Duration.ofHours(24)

sealed interface Protection {
    object On : Protection
    data class DisablePending(val requestedAt: Instant) : Protection
    object Off : Protection
}

fun Protection.effective(now: Instant): Protection =
    if (this is Protection.DisablePending && !now.isBefore(requestedAt + DISABLE_DELAY)) Protection.Off else this

fun Protection.isActive(now: Instant): Boolean = effective(now) != Protection.Off
