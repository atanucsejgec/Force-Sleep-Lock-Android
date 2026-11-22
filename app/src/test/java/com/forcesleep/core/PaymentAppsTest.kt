package com.forcesleep.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class PaymentAppsTest {
    private val now = Instant.parse("2026-11-22T10:00:00Z")
    private val defaults = PaymentApps.DEFAULTS.map { PaymentApp(it, Instant.EPOCH) }

    @Test fun `default payment apps are allowed immediately`() {
        for (p in listOf("net.one97.paytm", "in.org.npci.upiapp", "in.jfs.jiofinance",
                "com.google.android.apps.nbu.paisa.user", "com.phonepe.app"))
            assertTrue(p, PaymentApps.allows(p, defaults, now))
    }

    @Test fun `phone whatsapp home sms and system dialogs are allowed`() {
        for (p in listOf("com.samsung.android.dialer", "com.whatsapp", "com.sec.android.app.launcher",
                "com.samsung.android.messaging", "com.android.intentresolver",
                "com.google.android.permissioncontroller", "com.forcesleep", "android"))
            assertTrue(p, PaymentApps.allows(p, defaults, now))
    }

    @Test fun `settings uninstaller and browsers end payment mode`() {
        for (p in listOf("com.android.settings", "com.google.android.packageinstaller", "com.android.chrome",
                "com.google.android.youtube", "com.samsung.android.forest"))
            assertFalse(p, PaymentApps.allows(p, defaults, now))
    }

    @Test fun `user-added app waits 24 hours`() {
        val added = PaymentApp("com.example.bank", now - Duration.ofHours(23))
        assertFalse(PaymentApps.allows("com.example.bank", defaults + added, now))
        assertTrue(PaymentApps.allows("com.example.bank", defaults + added, now + Duration.ofHours(1)))
    }

    @Test fun `removed default is no longer allowed`() =
        assertFalse(PaymentApps.allows("net.one97.paytm", defaults.filter { it.pkg != "net.one97.paytm" }, now))
}
