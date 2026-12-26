package com.forcesleep.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.forcesleep.data.Store
import com.forcesleep.service.GuardService

/** Shared scaffold for Force Sleep's screens: dark scrolling column, system-bar insets, 30 s refresh. */
abstract class Screen : Activity() {
    protected lateinit var store: Store
    protected lateinit var list: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() { render(); handler.postDelayed(this, 30_000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val pad = Ui.dp(this, 18)
        list.setPadding(pad, 0, pad, pad)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
            addView(list)
        }
        Ui.applySystemBarPadding(scroll, 0)
        setContentView(scroll)
        @Suppress("DEPRECATION") run {
            window.statusBarColor = Ui.BG
            window.navigationBarColor = Ui.BG
        }
    }

    override fun onResume() { super.onResume(); handler.post(ticker) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(ticker) }

    protected fun render() {
        list.removeAllViews()
        build()
        GuardService.instance?.refresh()
    }

    /** Adds this screen's views to [list]. */
    protected abstract fun build()

    // ---------- helpers ----------

    protected fun add(v: View) = list.addView(v)
    protected fun open(i: Intent) { runCatching { startActivity(i) } }

    protected fun card(title: String, icon: String): LinearLayout =
        Ui.card(this).also { it.addView(Ui.cardTitle(this, title, icon)); list.addView(it) }

    /** "‹  Title" bar for sub-screens. */
    protected fun backHeader(title: String, subtitle: String) {
        add(TextView(this).apply {
            text = "‹  Back"
            textSize = 16f
            setTextColor(Ui.MUTED)
            val p = Ui.dp(this@Screen, 8)
            setPadding(0, p, p, p)
            setOnClickListener { finish() }
        })
        add(Ui.text(this, title, 28f, Ui.TEXT, bold = true).apply { setPadding(0, Ui.dp(this@Screen, 8), 0, 0) })
        add(Ui.text(this, subtitle, 15f))
    }

    /** One setup step: what to turn on, whether it is on ([done] null: Android can't tell us), and a way to get there. */
    protected fun step(c: LinearLayout, label: String, done: Boolean?, hint: String, action: String? = "Open", onClick: () -> Unit = {}) {
        val chip = when (done) {
            true -> Ui.chip(this, "Done", Ui.GOOD)
            false -> Ui.chip(this, "To do", Ui.WARN)
            null -> Ui.chip(this, "Check", Ui.MUTED)
        }
        c.addView(Ui.row(this, label, chip, action) { onClick() })
        c.addView(Ui.text(this, hint, 13f).apply { setPadding(0, 0, 0, Ui.dp(this@Screen, 6)) })
    }

    /** A tappable card that opens another screen. */
    protected fun navCard(title: String, icon: String, summary: String, chip: View?, onClick: () -> Unit) {
        val c = Ui.card(this)
        c.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.cardTitle(this@Screen, title, icon).apply { setPadding(0, 0, 0, 0) },
                LinearLayout.LayoutParams(0, WRAP, 1f))
            if (chip != null) addView(chip, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = Ui.dp(this@Screen, 10) })
            addView(Ui.text(this@Screen, "›", 26f, Ui.MUTED))
        })
        c.addView(Ui.text(this, summary, 14f).apply { setPadding(0, Ui.dp(this@Screen, 6), 0, 0) })
        c.isClickable = true
        c.foreground = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(android.graphics.Color.argb(40, 255, 255, 255)), null,
            Ui.rounded(this, android.graphics.Color.WHITE, 20))
        c.setOnClickListener { onClick() }
        list.addView(c)
    }

    companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
