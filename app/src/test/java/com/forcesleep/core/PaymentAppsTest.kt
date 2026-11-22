package com.forcesleep.core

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

    @Test fun `every listed app has a name`() {
        for ((pkg, name) in PaymentApps.APPS) assertTrue(pkg, name.isNotBlank())
    }
}
