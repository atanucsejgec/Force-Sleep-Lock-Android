package com.forcesleep.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import com.forcesleep.core.CallUnlock
import com.forcesleep.core.Schedule
import com.forcesleep.core.UnlockQuota
import com.forcesleep.core.Verdict
import com.forcesleep.data.Store
import com.forcesleep.ui.Ui
import com.forcesleep.ui.UnlockActivity
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Full-screen block screen drawn above every app via TYPE_ACCESSIBILITY_OVERLAY. */
private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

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
        val ctx = service
        val root = object : LinearLayout(ctx) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean =
                if (event.keyCode == KeyEvent.KEYCODE_BACK) true else super.dispatchKeyEvent(event)
        }.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.BG)
            val p = Ui.dp(ctx, 28)
            setPadding(p, p, p, p)
            isFocusable = true
            isFocusableInTouchMode = true
        }

        fun centered(s: String, size: Float, color: Int = Ui.TEXT, bold: Boolean = false, topDp: Int = 0) =
            root.addView(Ui.text(ctx, s, size, color, bold).apply {
                gravity = Gravity.CENTER
                setPadding(0, Ui.dp(ctx, topDp), 0, 0)
            }, LinearLayout.LayoutParams(MATCH, WRAP))
        fun chip(s: String, color: Int) = root.addView(Ui.chip(ctx, s, color).apply { textSize = 14f },
            LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = Ui.dp(ctx, 14); gravity = Gravity.CENTER_HORIZONTAL })
        fun spacer(dp: Int) = root.addView(View(ctx), LinearLayout.LayoutParams(1, Ui.dp(ctx, dp)))
        fun goHome() { hide(); service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) }

        when (verdict) {
            Verdict.BLOCK_NIGHT -> {
                val end = Schedule.blockEndsAt(LocalDateTime.now()).format(DateTimeFormatter.ofPattern("h:mm a"))
                centered("🌙", 64f)
                centered("Sleep time", 34f, bold = true, topDp = 8)
                centered("Phone, WhatsApp, Camera and payments still work.", 15f, Ui.MUTED, topDp = 4)
                chip("Unlocks at $end", Ui.ACCENT)
                spacer(28)
                root.addView(Ui.primaryButton(ctx, "Open Phone") { launch(Intent(Intent.ACTION_DIAL)) })
                root.addView(LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(Ui.secondaryButton(ctx, "📷 Camera") {
                        launch(Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                    }, LinearLayout.LayoutParams(0, WRAP, 1f))
                    addView(View(ctx), LinearLayout.LayoutParams(Ui.dp(ctx, 10), 1))
                    addView(Ui.secondaryButton(ctx, "💳 Pay") {
                        hide(); launch(Intent(service, com.forcesleep.ui.PaymentActivity::class.java))
                    }, LinearLayout.LayoutParams(0, WRAP, 1f))
                })
                root.addView(Ui.secondaryButton(ctx, "Go home") { goHome() })

                val now = Instant.now()
                if (store.trustedNumbers.any { it.isActiveAt(now) }) {
                    val missed = CallUnlock.missedCount(store.callRecords, calls.since(), store.trustedNumbers)
                    val card = Ui.card(ctx)
                    card.addView(Ui.cardTitle(ctx, "Need your phone?", "📞"))
                    card.addView(Ui.text(ctx, "Call a trusted contact from the Phone app. If they pick up — or after " +
                        "${CallUnlock.MISSED_NEEDED} unanswered calls — you get ${CallUnlock.LENGTH.toMinutes()} min.", 14f))
                    val dots = "●".repeat(missed.coerceAtMost(CallUnlock.MISSED_NEEDED)) +
                        "○".repeat((CallUnlock.MISSED_NEEDED - missed).coerceAtLeast(0))
                    card.addView(Ui.row(ctx, "Unanswered calls", Ui.chip(ctx, "$dots  $missed / ${CallUnlock.MISSED_NEEDED}", Ui.WARN), null, null))
                    root.addView(card, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = Ui.dp(ctx, 24) })
                }

                val left = UnlockQuota.unlocksLeft(store.unlockLog, LocalDateTime.now())
                spacer(8)
                root.addView(Ui.text(ctx, if (left > 0) "Emergency unlock · $left left this week" else "No emergency unlocks left this week",
                    14f, Ui.MUTED).apply {
                    gravity = Gravity.CENTER
                    val p = Ui.dp(ctx, 14)
                    setPadding(p, p, p, p)
                    if (left > 0) setOnClickListener { hide(); launch(Intent(service, UnlockActivity::class.java)) }
                    else alpha = 0.5f
                }, LinearLayout.LayoutParams(MATCH, WRAP))
            }
            Verdict.BLOCK_CLOCK -> {
                centered("⏰", 64f)
                centered("Automatic time is off", 28f, bold = true, topDp = 8)
                centered("Turn on automatic date & time and automatic time zone to use your phone.", 16f, Ui.MUTED, topDp = 8)
                spacer(28)
                root.addView(Ui.primaryButton(ctx, "Fix date & time") {
                    store.settingsPassUntil = Instant.now().plusSeconds(120)
                    hide()
                    launch(Intent(Settings.ACTION_DATE_SETTINGS))
                })
                root.addView(Ui.secondaryButton(ctx, "Open Phone") { launch(Intent(Intent.ACTION_DIAL)) })
            }
            Verdict.BLOCK_GUARD -> {
                centered("🔒", 64f)
                centered("Force Sleep is protected", 28f, bold = true, topDp = 8)
                centered("To turn it off, open Force Sleep and tap \"Disable protection\". It takes 24 hours.", 16f, Ui.MUTED, topDp = 8)
                spacer(28)
                root.addView(Ui.primaryButton(ctx, "Go home") { goHome() })
            }
            Verdict.BLOCK_LEND -> {
                val guard = service as? GuardService
                val what = store.lend?.let { guard?.describe(it) } ?: "one app"
                centered("🤝", 64f)
                centered("This phone is lent", 28f, bold = true, topDp = 8)
                centered("Only this can be used right now:", 16f, Ui.MUTED, topDp = 8)
                chip(what, Ui.ACCENT)
                spacer(28)
                root.addView(Ui.primaryButton(ctx, "Back to ${store.lend?.chat ?: what}") { guard?.returnToTarget() })
                root.addView(Ui.secondaryButton(ctx, "Owner: end lend mode") {
                    hide(); launch(Intent(service, com.forcesleep.ui.LendUnlockActivity::class.java))
                })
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
