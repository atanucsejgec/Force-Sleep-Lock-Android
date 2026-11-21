package com.forcesleep.ui

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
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
        clock = TextView(this).apply { textSize = 64f; setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(10, 12, 20))
            setPadding(64, 64, 64, 64)
            addView(TextView(this@UnlockActivity).apply {
                text = "Emergency unlock"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            })
            addView(clock)
            addView(TextView(this@UnlockActivity).apply {
                text = "Stay on this screen. If you leave, the timer starts over.\n" +
                    "Then the phone opens for ${store.unlockLength.toMinutes().let { if (it > 0) "$it minutes" else "${store.unlockLength.seconds} seconds" }}."
                textSize = 16f; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER
            })
        })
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
}
