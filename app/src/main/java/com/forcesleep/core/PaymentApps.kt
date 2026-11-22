package com.forcesleep.core

import java.time.Duration
import java.time.Instant

/** An app allowed during payment mode. User-added ones count 24 h after adding. */
data class PaymentApp(val pkg: String, val addedAt: Instant) {
    fun isActiveAt(t: Instant): Boolean = !t.isBefore(addedAt + ACTIVATION_DELAY)

    companion object {
        val ACTIVATION_DELAY: Duration = Duration.ofHours(24)
    }
}

/** What may be in front while payment mode has the blocker switched off. Anything else ends it. */
object PaymentApps {
    /** Seeded once, active immediately. */
    val DEFAULTS = listOf(
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "in.jfs.jiofinance",
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
    )

    /** Needed around a payment: calls, home screen, OTP SMS, Android's own pop-ups. */
    val SUPPORT: Set<String> = Policy.ALWAYS_ALLOWED + setOf(
        "android",
        "com.android.intentresolver",
        "com.google.android.permissioncontroller",
        "com.samsung.android.messaging",
        "com.google.android.apps.messaging",
    )

    fun allows(pkg: String, apps: List<PaymentApp>, now: Instant): Boolean =
        pkg in SUPPORT || apps.any { it.pkg == pkg && it.isActiveAt(now) }
}
