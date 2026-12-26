package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentAppsTest {
    @Test fun `popular upi apps are allowed`() {
        for (p in listOf("com.phonepe.app", "com.google.android.apps.nbu.paisa.user", "net.one97.paytm", "com.naviapp",
                "money.super.payments", "in.org.npci.upiapp", "com.dreamplug.androidapp", "in.jfs.jiofinance"))
            assertTrue(p, PaymentApps.allows(p))
    }

    @Test fun `bank apps are allowed`() {
        for (p in listOf("com.sbi.lotusintouch", "com.csam.icici.bank.imobile", "com.snapwork.hdfc",
                "com.canarabank.mobility", "com.canarabhim.upiapp.mobility"))
            assertTrue(p, PaymentApps.allows(p))
    }

    @Test fun `phone whatsapp home sms and system dialogs are allowed`() {
        for (p in listOf("com.samsung.android.dialer", "com.whatsapp", "com.sec.android.app.launcher",
                "com.samsung.android.messaging", "com.android.intentresolver",
                "com.google.android.permissioncontroller", "com.forcesleep", "android"))
            assertTrue(p, PaymentApps.allows(p))
    }

    @Test fun `settings uninstaller browsers shopping and entertainment end payment mode`() {
        for (p in listOf("com.android.settings", "com.google.android.packageinstaller", "com.android.chrome",
                "com.google.android.youtube", "com.samsung.android.forest", "in.amazon.mShop.android.shopping",
                "com.jio.myjio", "com.instagram.android"))
            assertFalse(p, PaymentApps.allows(p))
    }

    // Paytm's app lock (24 Dec 2026): Android's PIN / fingerprint prompt is a screen of the Settings app.
    @Test fun `the phone's pin or fingerprint prompt does not end payment mode`() {
        for (c in listOf("ConfirmDeviceCredentialActivity", "ConfirmDeviceCredentialActivity\$InternalActivity",
                "ConfirmLockPassword", "ConfirmLockPattern"))
            assertTrue(c, PaymentApps.allows("com.android.settings", "com.android.settings.password.$c"))
        assertTrue(PaymentApps.allows("com.samsung.android.biometrics.app.setting", null))
    }

    @Test fun `every other settings screen still ends payment mode`() {
        for (c in listOf(null, "com.android.settings.Settings", "com.android.settings.SubSettings",
                "com.android.settings.password.ChooseLockGeneric",
                "com.android.settings.Settings\$AccessibilitySettingsActivity",
                "com.android.settings.Settings\$AppUsageAccessSettingsActivity"))
            assertFalse("$c", PaymentApps.allows("com.android.settings", c))
    }

    @Test fun `another app cannot pass as the pin prompt`() =
        assertFalse(PaymentApps.allows("com.instagram.android", "com.android.settings.password.ConfirmDeviceCredentialActivity"))

    @Test fun `every listed app has a name`() {
        for ((pkg, name) in PaymentApps.APPS) assertTrue(pkg, name.isNotBlank())
    }

    // ---- tapping a payment app's icon on the home screen ----

    private val labels = mapOf("com.phonepe.app" to "PhonePe", "com.sbi.upi" to "BHIM SBI Pay", "in.org.npci.upiapp" to "BHIM")

    @Test fun `an icon tap is matched by the app's name`() {
        assertEquals("com.phonepe.app", PaymentApps.tapped(labels, listOf("PhonePe")))
        assertEquals("com.phonepe.app", PaymentApps.tapped(labels, listOf("PhonePe, 2 notifications")))
        assertEquals("com.sbi.upi", PaymentApps.tapped(labels, listOf("BHIM SBI Pay")))
    }

    @Test fun `a scan and pay shortcut counts although it does not name its app`() {
        for (s in listOf("Scan & pay", "Scan & Pay", "Scan and pay"))
            assertEquals(s, PaymentApps.SHORTCUT, PaymentApps.tapped(labels, listOf(s)))
    }

    @Test fun `other icons and folders are not payment apps`() {
        for (s in listOf("YouTube", "PhonePe Business", "Payments", ""))
            assertEquals(s, null, PaymentApps.tapped(labels, listOf(s)))
    }
}
