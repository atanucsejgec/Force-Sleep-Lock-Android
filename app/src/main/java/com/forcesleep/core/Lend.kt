package com.forcesleep.core

/** What a lent phone is locked to: one app, and for WhatsApp optionally one chat (by its title). */
data class LendTarget(val pkg: String, val chat: String?) {
    fun encode(): String = if (chat == null) pkg else "$pkg\n$chat"

    companion object {
        fun decode(s: String?): LendTarget? {
            if (s.isNullOrEmpty()) return null
            val i = s.indexOf('\n')
            return if (i < 0) LendTarget(s, null) else LendTarget(s.substring(0, i), s.substring(i + 1))
        }
    }
}

/** Lend mode: someone borrowed the phone; keep them in [LendTarget] until the owner unlocks. */
object Lend {
    val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")

    /** System pieces a guest may always see: status bar/shade (closed by the service), dialogs, incoming calls. */
    val HELPERS = setOf(
        "android",
        "com.android.systemui",
        "com.samsung.android.incallui",
        "com.android.server.telecom",
        "com.google.android.permissioncontroller",
        "com.samsung.android.biometrics.app.setting", // Samsung's PIN / fingerprint prompt
    )

    /** Our only screen a guest may see: the owner's PIN check. */
    const val UNLOCK_SCREEN = "com.forcesleep.ui.LendUnlockActivity"

    /** The ringing alarm, which must stay reachable: whoever holds the phone has to be able to stop it. */
    private const val WAKE_SCREEN = "com.forcesleep.ui.WakeActivity"

    fun allows(t: LendTarget, w: Window, wakeActive: Boolean = false): Boolean {
        if (w.pkg in HELPERS) return true
        if (w.pkg == "com.forcesleep") return w.className == UNLOCK_SCREEN || (wakeActive && w.className == WAKE_SCREEN)
        if (w.pkg == Policy.SETTINGS && w.className?.contains("ConfirmLock") == true) return true // PIN check, Android < 11
        if (w.pkg != t.pkg) return false
        if (t.chat == null || t.pkg !in WHATSAPP) return true
        if (w.showsChatList || w.className?.contains("HomeActivity") == true) return false
        return w.chatTitle == null || w.chatTitle == t.chat
    }
}
