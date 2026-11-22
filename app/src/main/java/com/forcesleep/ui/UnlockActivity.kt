package com.forcesleep.ui

import android.app.Activity
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.view.ViewGroup
import com.forcesleep.core.UnlockQuota
import com.forcesleep.data.Store
import com.forcesleep.data.unlockLength
import com.forcesleep.data.unlockWait
import com.forcesleep.service.GuardService
import java.time.Instant
import java.time.LocalDateTime

/**
 * Emergency unlock: stare at a countdown. Leaving (or screen off) cancels it,
 * and next time it starts again from the beginning.
 */
class UnlockActivity : Activity() {
    private lateinit var store: Store
    private var timer: CountDownTimer? = null
    private lateinit var clock: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        clock = Ui.text(this, "", 72f, Ui.TEXT, bold = true).apply { gravity = Gravity.CENTER }
        val unlockFor = store.unlockLength.toMinutes().let { if (it > 0) "$it minutes" else "${store.unlockLength.seconds} seconds" }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.BG)
            val p = Ui.dp(this@UnlockActivity, 28)
            setPadding(p, p, p, p)
            addView(Ui.text(this@UnlockActivity, "⏳", 56f).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(MATCH, WRAP))
            addView(Ui.text(this@UnlockActivity, "Emergency unlock", 28f, Ui.TEXT, bold = true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(MATCH, WRAP))
            addView(Ui.chip(this@UnlockActivity, "Then $unlockFor of normal use", Ui.WARN).apply { textSize = 14f },
                LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = Ui.dp(this@UnlockActivity, 12) })
            val card = Ui.card(this@UnlockActivity)
            card.gravity = Gravity.CENTER
            card.addView(clock, LinearLayout.LayoutParams(MATCH, WRAP))
            card.addView(Ui.text(this@UnlockActivity, "Stay on this screen. If you leave or the screen turns off, " +
                "the timer starts again from the beginning.", 14f).apply { gravity = Gravity.CENTER })
            addView(card, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = Ui.dp(this@UnlockActivity, 24) })
            addView(Ui.secondaryButton(this@UnlockActivity, "Never mind — go back to sleep") { finish() })
        }
        setContentView(root)
        @Suppress("DEPRECATION") run {
            window.statusBarColor = Ui.BG
            window.navigationBarColor = Ui.BG
        }
    }

    override fun onResume() {
        super.onResume()
        if (UnlockQuota.unlocksLeft(store.unlockLog, LocalDateTime.now()) <= 0) {
            clock.text = "0 left"
            return
        }
        timer = object : CountDownTimer(store.unlockWait.toMillis(), 1000) {
            override fun onTick(ms: Long) {
                val s = (ms + 999) / 1000
                clock.text = "%d:%02d".format(s / 60, s % 60)
            }
            override fun onFinish() = complete()
        }.start()
    }

    override fun onPause() {
        super.onPause()
        timer?.cancel()
        timer = null
        if (!isFinishing) finish()
    }

    private fun complete() {
        val now = LocalDateTime.now()
        if (UnlockQuota.unlocksLeft(store.unlockLog, now) > 0) {
            store.addUnlock(now)
            store.unlockUntil = Instant.now().plus(store.unlockLength)
        }
        GuardService.instance?.refresh()
        finish()
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
