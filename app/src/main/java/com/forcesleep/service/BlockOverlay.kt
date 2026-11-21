package com.forcesleep.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.forcesleep.core.CallUnlock
import com.forcesleep.core.Schedule
import com.forcesleep.core.UnlockQuota
import com.forcesleep.core.Verdict
import com.forcesleep.data.Store
import com.forcesleep.ui.UnlockActivity
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Full-screen block screen drawn above every app via TYPE_ACCESSIBILITY_OVERLAY. */
class BlockOverlay(private val service: AccessibilityService, private val store: Store, private val calls: CallWatcher) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var shown: Verdict? = null
    private var shownKey: String? = null
    private val audio = service.getSystemService(AudioManager::class.java)
    /** Holding media focus makes video/music apps underneath pause. */
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
        .setOnAudioFocusChangeListener { }
        .build()

    fun show(verdict: Verdict) {
        val key = "$verdict|${UnlockQuota.unlocksLeft(store.unlockLog, LocalDateTime.now())}|" +
            CallUnlock.missedCount(store.callRecords, calls.since(), store.trustedNumbers)
        if (shown == verdict && shownKey == key && view != null) return
        hide()
        val v = build(verdict)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        if (android.os.Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        wm.addView(v, lp)
        view = v
        shown = verdict
        shownKey = key
        runCatching { audio.requestAudioFocus(focus) }
    }

    fun hide() {
        if (view != null) runCatching { audio.abandonAudioFocusRequest(focus) }
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        shown = null
        shownKey = null
    }

    private fun build(verdict: Verdict): View {
        val root = object : LinearLayout(service) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean =
                if (event.keyCode == KeyEvent.KEYCODE_BACK) true else super.dispatchKeyEvent(event)
        }.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(10, 12, 20))
            setPadding(64, 64, 64, 64)
            isFocusable = true
            isFocusableInTouchMode = true
        }

        fun text(s: String, size: Float, color: Int = Color.WHITE) = root.addView(TextView(service).apply {
            text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER; setPadding(0, 16, 0, 16)
        })
        fun button(label: String, enabled: Boolean = true, onClick: () -> Unit) = root.addView(Button(service).apply {
            text = label; isEnabled = enabled; isAllCaps = false; setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 24 })

        when (verdict) {
            Verdict.BLOCK_NIGHT -> {
                val end = Schedule.blockEndsAt(LocalDateTime.now()).format(DateTimeFormatter.ofPattern("h:mm a"))
                text("🌙", 56f)
                text("Sleep time", 30f)
                text("Phone unlocks at $end.\nCalls and WhatsApp still work.", 17f, Color.LTGRAY)
                button("Open Phone") { launch(Intent(Intent.ACTION_DIAL)) }
                button("Go home") {
                    hide()
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                }
                val now = Instant.now()
                if (store.trustedNumbers.any { it.isActiveAt(now) }) {
                    val missed = CallUnlock.missedCount(store.callRecords, calls.since(), store.trustedNumbers)
                    text("Need the phone? Call one of your trusted contacts from the Phone app.\n" +
                        "If someone picks up, or after ${CallUnlock.MISSED_NEEDED} unanswered calls " +
                        "(ringing ${CallUnlock.MIN_RING.seconds}+ s), the phone unlocks for ${CallUnlock.LENGTH.toMinutes()} min.\n" +
                        "Unanswered calls tonight: $missed of ${CallUnlock.MISSED_NEEDED}", 15f, Color.LTGRAY)
                }
                val left = UnlockQuota.unlocksLeft(store.unlockLog, LocalDateTime.now())
                button("Emergency unlock ($left left this week)", enabled = left > 0) {
                    hide()
                    launch(Intent(service, UnlockActivity::class.java))
                }
            }
            Verdict.BLOCK_CLOCK -> {
                text("⏰", 56f)
                text("Automatic time is off", 26f)
                text("Turn on automatic date & time and automatic time zone to use your phone.", 17f, Color.LTGRAY)
                button("Fix date & time") {
                    store.settingsPassUntil = Instant.now().plusSeconds(120)
                    hide()
                    launch(Intent(Settings.ACTION_DATE_SETTINGS))
                }
                button("Open Phone") { launch(Intent(Intent.ACTION_DIAL)) }
            }
            Verdict.BLOCK_GUARD -> {
                text("🔒", 56f)
                text("Force Sleep is protected", 26f)
                text("To turn it off, open Force Sleep and tap \"Disable protection\". It takes 24 hours.", 17f, Color.LTGRAY)
                button("Go home") {
                    hide()
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                }
            }
            Verdict.ALLOW -> {}
        }
        root.post { root.requestFocus() }
        return root
    }

    private fun launch(i: Intent) {
        runCatching { service.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
