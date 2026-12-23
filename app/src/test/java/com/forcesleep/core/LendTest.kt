package com.forcesleep.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LendTest {
    private val wa = LendTarget("com.whatsapp", "Mom")
    private val chrome = LendTarget("com.android.chrome", null)

    private fun w(pkg: String, cls: String? = null, chat: String? = null, list: Boolean = false) =
        Window(pkg, cls, emptyList(), chatTitle = chat, showsChatList = list)

    @Test fun `target app is allowed`() = assertTrue(Lend.allows(chrome, w("com.android.chrome")))
    @Test fun `other apps are blocked`() {
        for (p in listOf("com.instagram.android", "com.android.settings", "com.sec.android.app.launcher",
                "com.sec.android.gallery3d", "com.whatsapp"))
            assertFalse(p, Lend.allows(chrome, w(p)))
    }
    @Test fun `system ui and incoming calls are allowed`() {
        for (p in listOf("com.android.systemui", "android", "com.samsung.android.incallui", "com.android.server.telecom"))
            assertTrue(p, Lend.allows(chrome, w(p)))
    }
    @Test fun `only our owner-unlock screen is allowed from force sleep`() {
        assertTrue(Lend.allows(chrome, w("com.forcesleep", "com.forcesleep.ui.LendUnlockActivity")))
        assertFalse(Lend.allows(chrome, w("com.forcesleep", "com.forcesleep.ui.MainActivity")))
        assertFalse(Lend.allows(chrome, w("com.forcesleep", null)))
    }
    @Test fun `lent chat is allowed`() = assertTrue(Lend.allows(wa, w("com.whatsapp", "com.whatsapp.Conversation", chat = "Mom")))
    @Test fun `other chat is blocked`() = assertFalse(Lend.allows(wa, w("com.whatsapp", "com.whatsapp.Conversation", chat = "Boss")))
    @Test fun `chat list is blocked`() {
        assertFalse(Lend.allows(wa, w("com.whatsapp", "com.whatsapp.home.ui.HomeActivity")))
        assertFalse(Lend.allows(wa, w("com.whatsapp", null, list = true)))
    }
    @Test fun `other screens opened from the chat are allowed`() =
        assertTrue(Lend.allows(wa, w("com.whatsapp", "com.whatsapp.camera.CameraActivity")))
    @Test fun `whatsapp without a chat lock allows the whole app`() =
        assertTrue(Lend.allows(LendTarget("com.whatsapp", null), w("com.whatsapp", "com.whatsapp.home.ui.HomeActivity", list = true)))
    @Test fun `dialer target allows call screens`() {
        val d = LendTarget("com.samsung.android.dialer", null)
        assertTrue(Lend.allows(d, w("com.samsung.android.dialer")))
        assertTrue(Lend.allows(d, w("com.samsung.android.incallui")))
    }
    @Test fun `round trip encoding`() {
        assertTrue(LendTarget.decode(wa.encode()) == wa)
        assertTrue(LendTarget.decode(chrome.encode()) == chrome)
        assertTrue(LendTarget.decode(null) == null)
    }

    @Test fun `owner pin and fingerprint prompts are allowed`() {
        assertTrue(Lend.allows(chrome, w("com.samsung.android.biometrics.app.setting")))
        assertTrue(Lend.allows(chrome, w("com.android.settings", "com.android.settings.password.ConfirmLockPassword")))
        assertFalse(Lend.allows(chrome, w("com.android.settings", "com.android.settings.Settings")))
    }

    @Test fun `alarm screen is allowed only while an alarm is active`() {
        val wake = w("com.forcesleep", "com.forcesleep.ui.WakeActivity")
        assertTrue(Lend.allows(chrome, wake, wakeActive = true))
        assertFalse(Lend.allows(chrome, wake, wakeActive = false))
        assertFalse(Lend.allows(chrome, w("com.forcesleep", "com.forcesleep.ui.MainActivity"), wakeActive = true))
    }
}
