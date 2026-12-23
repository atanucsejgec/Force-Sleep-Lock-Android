package com.forcesleep.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import com.forcesleep.core.Paragraphs
import com.forcesleep.core.ReadMatch
import com.forcesleep.core.WakePhase
import com.forcesleep.core.WakeRules
import com.forcesleep.core.WakeSession
import com.forcesleep.data.Store
import com.forcesleep.data.wakeReadTime
import com.forcesleep.service.SpeechReader
import com.forcesleep.service.WakeService
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The alarm, over the lock screen: ringing, then the paragraph to read aloud (or type), then done.
 * [WakeService] keeps the time; this screen shows it. In practice mode there is no alarm behind it.
 */
open class WakeActivity : Activity() {
    private lateinit var store: Store
    private lateinit var root: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val practice by lazy { intent.getBooleanExtra(PRACTICE, false) }
    private var practiceSession: WakeSession? = null

    private var shown: WakeSession? = null
    private var over = false
    /** Start of the alarm that was just passed; the service needs a moment to clear it. */
    private var passedAlarm: Instant? = null
    private var speech: SpeechReader? = null
    private var speechBroken = false
    private var heardAt = 0L

    private var clock: TextView? = null
    private var timer: TextView? = null
    private var progress: TextView? = null
    private var bar: ProgressBar? = null
    private var paragraph: TextView? = null
    private var hearing: TextView? = null
    private var typeButton: View? = null

    private val tick = object : Runnable {
        override fun run() { update(); if (!isFinishing) handler.postDelayed(this, 250) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (!practice) {
            if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
            else @Suppress("DEPRECATION") window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        if (Build.VERSION.SDK_INT >= 33)
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
        }
        applyInsets()
        setContentView(root)
        @Suppress("DEPRECATION") run {
            window.statusBarColor = Ui.BG
            window.navigationBarColor = Ui.BG
        }
        if (practice) newPractice()
    }

    /** Like [Ui.applySystemBarPadding], but also keeps the typing field above the keyboard. */
    private fun applyInsets() {
        val side = Ui.dp(this, 22)
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(android.view.WindowInsets.Type.systemBars() or
                    android.view.WindowInsets.Type.displayCutout() or android.view.WindowInsets.Type.ime())
                v.setPadding(side + b.left, b.top + side, side + b.right, b.bottom + side)
            } else @Suppress("DEPRECATION")
                v.setPadding(side, insets.systemWindowInsetTop + side, side, insets.systemWindowInsetBottom + side)
            insets
        }
    }

    override fun onResume() {
        super.onResume()
        if (!practice) visible = true
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        visible = false
        handler.removeCallbacks(tick)
        stopSpeech()
        shown = null // build the screen again on return, which also starts listening again
    }

    override fun onStop() {
        super.onStop()
        if (over) finish() // "Good morning" has been seen
    }

    @SuppressLint("GestureBackNavigation") // Android 13+ uses the callback registered in onCreate
    @Deprecated("Android 12 and older")
    override fun onBackPressed() = back()

    /** Back can't dismiss a real alarm. */
    private fun back() { if (practice || over) finish() }

    // ---------- state ----------

    private fun newPractice() {
        val now = Instant.now()
        practiceSession = WakeRules.stopPressed(WakeRules.start(now, (0 until Paragraphs.ALL.size).random()), now, store.wakeReadTime)
    }

    private fun session(): WakeSession? = if (practice) practiceSession else store.wakeSession

    private fun update() {
        val s = session()
        if (over && !practice && s != null && s.startedAt != passedAlarm) { over = false; shown = null } // the next alarm
        if (over) return
        if (practice && s != null && !Instant.now().isBefore(s.deadline)) { over = true; stopSpeech(); showTimeUp(); return }
        if (s == null) { finish(); return } // it gave up, or was finished elsewhere
        val old = shown
        if (old == null || old.phase != s.phase || old.failedRounds != s.failedRounds) {
            shown = s
            stopSpeech()
            when (s.phase) {
                WakePhase.RINGING -> showRinging(s)
                WakePhase.READING -> showReading(s)
                WakePhase.TYPING -> showTyping(s)
            }
        }
        clock?.text = timeNow()
        s.deadline?.let { d ->
            val left = (Duration.between(Instant.now(), d).toMillis().coerceAtLeast(0) + 999) / 1000
            timer?.text = "%d:%02d".format(left / 60, left % 60)
            timer?.setTextColor(if (left <= 30) Ui.WARN else Ui.TEXT)
        }
        if (s.phase == WakePhase.READING) {
            if (SystemClock.elapsedRealtime() - heardAt > SILENT_MS) speechBroken = true
            typeButton?.visibility = if (WakeRules.canType(speechBroken, s.failedRounds)) View.VISIBLE else View.GONE
        }
    }

    private fun heard(text: String) {
        val s = shown ?: return
        if (over) return
        val p = Paragraphs.get(s.paragraph)
        val r = ReadMatch.check(p, text)
        val span = SpannableString(p)
        ReadMatch.tokens(p).forEachIndexed { i, t ->
            if (r.matched[i]) span.setSpan(ForegroundColorSpan(Ui.GOOD), t.start, t.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        paragraph?.text = span
        followReading(ReadMatch.tokens(p).getOrNull(r.matched.lastIndexOf(true))?.end)
        bar?.max = r.needed
        bar?.progress = r.count
        progress?.text = when {
            r.count < r.needed -> "${r.count} of ${r.needed} words"
            else -> "Enough words. Now finish the last sentence."
        }
        if (r.passed) passed()
    }

    /** With large text the paragraph doesn't fit: keep the words after the last read one in view. */
    private fun followReading(offset: Int?) {
        val text = paragraph ?: return
        val layout = text.layout ?: return
        val scroll = text.parent.parent as? ScrollView ?: return
        if (offset == null) return
        val lineBottom = text.top + text.paddingTop + layout.getLineBottom(layout.getLineForOffset(offset))
        val wanted = lineBottom - scroll.height / 2
        if (wanted > scroll.scrollY) scroll.smoothScrollTo(0, wanted)
    }

    private fun passed() {
        over = true
        passedAlarm = shown?.startedAt
        stopSpeech()
        if (!practice) WakeService.passed(this)
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(root.windowToken, 0)
        showDone()
    }

    // ---------- speech ----------

    private fun startSpeech() {
        heardAt = SystemClock.elapsedRealtime()
        speechBroken = false
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            speechBroken = true
            hearing?.text = "The microphone is not allowed. Type the paragraph instead."
            return
        }
        hearing?.text = "Listening… start reading."
        speech = SpeechReader(this, onText = { text ->
            heardAt = SystemClock.elapsedRealtime()
            hearing?.text = "I heard: …" + text.takeLast(60).substringAfter(' ', text.takeLast(60))
            heard(text)
        }, onBroken = {
            speechBroken = true
            hearing?.text = "Speech-to-text isn't working right now. You can type instead."
        }).also { it.start() }
    }

    private fun stopSpeech() { speech?.stop(); speech = null }

    // ---------- screens ----------

    private fun clear(center: Boolean) {
        root.removeAllViews()
        root.gravity = if (center) Gravity.CENTER else Gravity.TOP
        clock = null; timer = null; progress = null; bar = null; paragraph = null; hearing = null; typeButton = null
    }

    private fun centered(s: String, size: Float, color: Int = Ui.TEXT, bold: Boolean = false, topDp: Int = 0) =
        Ui.text(this, s, size, color, bold).apply {
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@WakeActivity, topDp), 0, 0)
        }.also { root.addView(it, LinearLayout.LayoutParams(MATCH, WRAP)) }

    private fun timeNow() = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))

    private fun gap(dp: Int) = root.addView(View(this), LinearLayout.LayoutParams(1, Ui.dp(this, dp)))

    private fun showRinging(s: WakeSession) {
        clear(center = true)
        centered("⏰", 64f)
        clock = centered(timeNow(), 48f, bold = true, topDp = 8)
        centered(if (s.failedRounds == 0) "Time to wake up" else "Time ran out. Try again.", 22f, topDp = 4)
        centered("Stop the alarm, then read a short paragraph aloud within ${minutes(store.wakeReadTime)}.", 16f, Ui.MUTED, topDp = 12)
        gap(28)
        root.addView(Ui.primaryButton(this, "Stop and read") { WakeService.stopPressed(this) }.apply {
            textSize = 20f
            val v = Ui.dp(this@WakeActivity, 22)
            setPadding(v, v, v, v)
        })
    }

    private fun showReading(s: WakeSession) {
        clear(center = false)
        header("Read this aloud")
        paragraphCard(s, 22f, weight = 1f)
        hearing = Ui.text(this, "", 14f).apply {
            maxLines = 2
            setPadding(0, Ui.dp(this@WakeActivity, 12), 0, 0)
        }
        root.addView(hearing)
        typeButton = Ui.secondaryButton(this, "Type it instead · ${minutes(WakeRules.TYPE_TIME)}") {
            if (practice) practiceSession = practiceSession?.let { WakeRules.startTyping(it, Instant.now()) }
            else WakeService.startTyping(this)
        }.apply { visibility = View.GONE }
        root.addView(typeButton)
        heard("")
        startSpeech()
    }

    private fun showTyping(s: WakeSession) {
        clear(center = false)
        header("Type this")
        paragraphCard(s, 17f, weight = 1f)
        val field = NoPasteEditText(this).apply {
            hint = "Type here. Small mistakes are fine."
            textSize = 17f
            setTextColor(Ui.TEXT)
            setHintTextColor(Ui.MUTED)
            background = Ui.rounded(this@WakeActivity, Ui.CARD, 14, Ui.ACCENT)
            val p = Ui.dp(this@WakeActivity, 14)
            setPadding(p, p, p, p)
            gravity = Gravity.TOP
            minLines = 3
            maxLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(e: Editable?) = heard(e.toString())
            })
        }
        root.addView(field, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = Ui.dp(this@WakeActivity, 12) })
        heard("")
        field.requestFocus()
        field.postDelayed({ getSystemService(InputMethodManager::class.java).showSoftInput(field, 0) }, 200)
    }

    private fun header(title: String) {
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.text(this@WakeActivity, title, 24f, Ui.TEXT, bold = true), LinearLayout.LayoutParams(0, WRAP, 1f))
            timer = Ui.text(this@WakeActivity, "", 30f, Ui.TEXT, bold = true)
            addView(timer)
        })
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progressTintList = ColorStateList.valueOf(Ui.GOOD)
            progressBackgroundTintList = ColorStateList.valueOf(Ui.MUTED)
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = Ui.dp(this@WakeActivity, 8) })
        progress = Ui.text(this, "", 14f)
        root.addView(progress)
    }

    private fun paragraphCard(s: WakeSession, size: Float, weight: Float) {
        val card = Ui.card(this)
        paragraph = Ui.text(this, Paragraphs.get(s.paragraph), size, Ui.TEXT).apply { setLineSpacing(0f, 1.3f) }
        card.addView(paragraph)
        val scroll = ScrollView(this).apply { addView(card) }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, weight))
    }

    private fun showDone() {
        clear(center = true)
        centered(if (practice) "✅" else "☀️", 64f)
        centered(if (practice) "That passes" else "Good morning", 32f, bold = true, topDp = 8)
        centered(if (practice) "Your voice is understood. The alarm will accept a reading like this."
            else "You read it. The alarm is off.", 16f, Ui.MUTED, topDp = 8)
        gap(28)
        root.addView(Ui.primaryButton(this, "Close") { finish() })
    }

    private fun showTimeUp() {
        clear(center = true)
        centered("⏳", 64f)
        centered("Time is up", 32f, bold = true, topDp = 8)
        centered("In the morning, the alarm would ring again now.", 16f, Ui.MUTED, topDp = 8)
        gap(28)
        root.addView(Ui.primaryButton(this, "Practice again") { newPractice(); shown = null; over = false; handler.removeCallbacks(tick); handler.post(tick) })
        root.addView(Ui.secondaryButton(this, "Close") { finish() })
    }

    private fun minutes(d: Duration) = if (d.toMinutes() > 0) "${d.toMinutes()} minutes" else "${d.seconds} seconds"

    /** The text has to be typed: no paste from the menu, and no big insert from a keyboard's clipboard. */
    private class NoPasteEditText(ctx: Context) : EditText(ctx) {
        init {
            filters = arrayOf(InputFilter { src, start, end, _, _, _ -> if (end - start > MAX_INSERT) "" else null })
        }
        override fun onTextContextMenuItem(id: Int): Boolean =
            if (id == android.R.id.paste || id == android.R.id.pasteAsPlainText) true else super.onTextContextMenuItem(id)
    }

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        private const val PRACTICE = "practice"
        private const val MAX_INSERT = 25
        /** Nothing heard for this long: maybe the microphone is broken, so offer typing. */
        private const val SILENT_MS = 45_000L

        /** A real alarm screen is on top. */
        @Volatile var visible = false
            private set

        fun intent(ctx: Context): Intent = Intent(ctx, WakeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

        fun practice(ctx: Context): Intent = Intent(ctx, WakePracticeActivity::class.java).putExtra(PRACTICE, true)
    }
}

/** The same screen without an alarm, as a separate activity so a real alarm never lands in a practice. */
class WakePracticeActivity : WakeActivity()
