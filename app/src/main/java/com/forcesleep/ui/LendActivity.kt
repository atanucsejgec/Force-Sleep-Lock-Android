package com.forcesleep.ui

import android.app.KeyguardManager
import android.content.Intent
import com.forcesleep.service.GuardService
import com.forcesleep.service.LendNotice

/** Lend mode: lock the phone to one app or one WhatsApp chat before handing it to someone. */
class LendActivity : Screen() {

    override fun build() {
        backHeader("Lend mode", "Lending your phone? Keep them in one app — or one WhatsApp chat.")

        val how = card("How it works", "🤝")
        listOf(
            "1" to "Tap Start below.",
            "2" to "Open the app — or the exact WhatsApp chat — you want to lend.",
            "3" to "Pull down the notification panel and tap the 🔒 Force Sleep notification.",
            "4" to "Hand over the phone. Other apps, other chats, home and recents are blocked.",
            "5" to "To get it back, tap Owner: end lend mode and use your PIN or fingerprint.",
        ).forEach { (n, t) -> how.addView(Ui.row(this, "$n.  $t", null, null, null)) }

        val c = card("Lend", "🔒")
        val secure = getSystemService(KeyguardManager::class.java).isDeviceSecure
        val running = GuardService.isEnabled(this)
        when {
            store.lend != null -> c.addView(Ui.text(this, "Lent right now.", 15f, Ui.TEXT))
            !secure -> c.addView(Ui.text(this, "Set a screen lock (PIN, pattern or password) first — it's how you end lend mode.", 14f, Ui.WARN))
            !running -> c.addView(Ui.text(this, "Force Sleep isn't running. Finish setup on the main screen first.", 14f, Ui.WARN))
            store.lendArmed -> {
                c.addView(Ui.chip(this, "Waiting — tap the notification", Ui.ACCENT))
                c.addView(Ui.text(this, "Open the app or chat, then pull down and tap the 🔒 Force Sleep notification.", 14f)
                    .apply { setPadding(0, Ui.dp(this@LendActivity, 10), 0, 0) })
                c.addView(Ui.primaryButton(this, "Go to home screen") { goHome() })
                c.addView(Ui.secondaryButton(this, "Cancel") { store.lendArmed = false; LendNotice.cancel(this); render() })
            }
            else -> {
                c.addView(Ui.text(this, "Works with any app: Phone, WhatsApp, YouTube, Chrome…", 14f))
                c.addView(Ui.primaryButton(this, "Start lend mode") {
                    store.lendArmed = true
                    LendNotice.arm(this)
                    goHome()
                })
            }
        }
    }

    private fun goHome() = open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
