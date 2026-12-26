package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PaymentWatchTest {
    private val phonePe = "com.phonepe.app"
    private val paytm = "net.one97.paytm"
    private val launcher = "com.sec.android.app.launcher"
    private val youtube = "com.google.android.youtube"
    private val settings = "com.android.settings"
    private val now = Instant.parse("2026-12-27T01:00:00Z")
    private val later = now.plusSeconds(60)

    private fun w(pkg: String, cls: String? = null) = Window(pkg, cls, emptyList())
    private fun s(pkg: String, cls: String? = null) = PaymentWatch.Screen(pkg, cls)

    // ---- pausing by itself ----

    @Test fun `opening a payment app pauses the blocker`() =
        assertEquals(phonePe, PaymentWatch.autoPauseFor(listOf(w(phonePe)), pausedFor = null))

    @Test fun `other apps do not pause it`() {
        for (p in listOf(launcher, youtube, "com.whatsapp", settings))
            assertNull(p, PaymentWatch.autoPauseFor(listOf(w(p)), pausedFor = null))
    }

    @Test fun `a payment app next to a blocked app does not pause it`() =
        assertNull(PaymentWatch.autoPauseFor(listOf(w(phonePe), w(youtube)), pausedFor = null))

    @Test fun `a payment app left open does not pause it a second time`() =
        assertNull(PaymentWatch.autoPauseFor(listOf(w(phonePe)), pausedFor = phonePe))

    @Test fun `a different payment app pauses it again`() =
        assertEquals(paytm, PaymentWatch.autoPauseFor(listOf(w(paytm)), pausedFor = phonePe))

    @Test fun `the paused app is remembered while it stays open`() =
        assertEquals(phonePe, PaymentWatch.stillOpen(listOf(w(phonePe)), phonePe))

    @Test fun `leaving the paused app lets the next opening pause again`() =
        assertNull(PaymentWatch.stillOpen(listOf(w(launcher)), phonePe))

    // ---- payment apps that hide their screen from accessibility services (Navi) ----

    @Test fun `a hidden payment app is known from the last screen that opened`() {
        val navi = s("com.naviapp", "com.navi.pay.entry.NaviPayActivity")
        assertEquals("com.naviapp", PaymentWatch.autoPauseFor(PaymentWatch.onScreen(emptyList(), navi), pausedFor = null))
    }

    @Test fun `another hidden app stays unknown`() =
        assertTrue(PaymentWatch.onScreen(emptyList(), s(youtube)).isEmpty())

    @Test fun `windows that can be read win over the last screen`() =
        assertEquals(listOf(w(youtube)), PaymentWatch.onScreen(listOf(w(youtube)), s(phonePe)))

    @Test fun `an icon tap may pause while nothing can be read but not next to a blocked app`() {
        assertTrue(PaymentWatch.mayPause(emptyList()))
        assertTrue(PaymentWatch.mayPause(listOf(w(launcher))))
        assertFalse(PaymentWatch.mayPause(listOf(w(launcher), w(youtube))))
    }

    // ---- when the pause is over ----

    @Test fun `pause goes on while only payment screens open`() =
        assertFalse(PaymentWatch.isOver(now, later, listOf(s(phonePe), s(launcher), s("com.whatsapp"))))

    @Test fun `pause is over when the time is up`() = assertTrue(PaymentWatch.isOver(now, now, emptyList()))

    @Test fun `pause is over as soon as another app opens`() =
        assertTrue(PaymentWatch.isOver(now, later, listOf(s(phonePe), s(youtube))))

    // ---- waiting for the owner to switch it back on ----

    @Test fun `home screen and other apps are covered until it is back on`() {
        for (p in listOf(launcher, youtube, settings, "com.google.android.packageinstaller"))
            assertTrue(p, PaymentWatch.covers(s(p), settingsPass = false))
    }

    @Test fun `apps that can hide the cover are left for the home screen`() {
        for (p in listOf(settings, youtube)) assertTrue(p, PaymentWatch.leavesFor(s(p), home = launcher))
        assertFalse(PaymentWatch.leavesFor(s(launcher), home = launcher))
        assertFalse(PaymentWatch.leavesFor(null, home = launcher))
    }

    @Test fun `an unknown screen is covered`() = assertTrue(PaymentWatch.covers(null, settingsPass = false))

    @Test fun `a payment still running calls and whatsapp are not covered`() {
        for (p in listOf(phonePe, "com.samsung.android.dialer", "com.samsung.android.incallui", "com.whatsapp", "com.forcesleep"))
            assertFalse(p, PaymentWatch.covers(s(p), settingsPass = false))
        assertFalse(PaymentWatch.covers(s(settings, "$settings.password.ConfirmLockPassword"), settingsPass = false))
    }

    @Test fun `the owner's own phone app is not covered`() =
        assertFalse(PaymentWatch.covers(s("com.google.android.dialer"), settingsPass = false, phoneApps = setOf("com.google.android.dialer")))

    @Test fun `the button opens accessibility settings but not device admin or other apps`() {
        assertFalse(PaymentWatch.covers(s(settings, "$settings.Settings\$AccessibilitySettingsActivity"), settingsPass = true))
        assertFalse(PaymentWatch.covers(s("com.samsung.accessibility"), settingsPass = true))
        assertTrue(PaymentWatch.covers(s(settings, "$settings.applications.specialaccess.deviceadmin.DeviceAdminAdd"), settingsPass = true))
        assertTrue(PaymentWatch.covers(s(youtube), settingsPass = true))
    }
}
