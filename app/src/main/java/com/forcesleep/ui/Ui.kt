package com.forcesleep.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.TextView

/** Small, dependency-free design kit for Force Sleep's screens (dark, calm, rounded cards). */
object Ui {
    val BG = Color.rgb(11, 13, 20)
    val CARD = Color.rgb(22, 26, 38)
    val CARD_BORDER = Color.rgb(34, 39, 56)
    val TEXT = Color.rgb(236, 239, 245)
    val MUTED = Color.rgb(148, 156, 176)
    val ACCENT = Color.rgb(129, 140, 248)
    val ACCENT_TEXT = Color.rgb(15, 17, 30)
    val GOOD = Color.rgb(74, 222, 128)
    val WARN = Color.rgb(251, 191, 36)
    val DANGER = Color.rgb(248, 113, 113)

    fun dp(ctx: Context, v: Number): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    fun rounded(ctx: Context, fill: Int, radiusDp: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(ctx, radiusDp).toFloat()
            if (stroke != null) setStroke(dp(ctx, 1), stroke)
        }

    /** Pads [v] by the status/navigation bars so nothing hides under them (edge-to-edge on Android 15+). */
    fun applySystemBarPadding(v: View, extraDp: Int) {
        val extra = dp(v.context, extraDp)
        v.setOnApplyWindowInsetsListener { view, insets ->
            val (top, bottom) = if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                b.top to b.bottom
            } else {
                @Suppress("DEPRECATION")
                insets.systemWindowInsetTop to insets.systemWindowInsetBottom
            }
            view.setPadding(extra, top + extra, extra, bottom + extra)
            if (view is ViewGroup) view.clipToPadding = true
            insets
        }
    }

    /** Like [applySystemBarPadding], but also keeps a typing field above the keyboard. */
    fun applyKeyboardPadding(v: View, sideDp: Int) {
        val side = dp(v.context, sideDp)
        v.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                    WindowInsets.Type.ime())
                view.setPadding(side + b.left, b.top + side, side + b.right, b.bottom + side)
            } else @Suppress("DEPRECATION")
                view.setPadding(side, insets.systemWindowInsetTop + side, side, insets.systemWindowInsetBottom + side)
            insets
        }
    }

    fun text(ctx: Context, s: CharSequence, sizeSp: Float = 15f, color: Int = MUTED, bold: Boolean = false) =
        TextView(ctx).apply {
            text = s
            textSize = sizeSp
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setLineSpacing(0f, 1.15f)
        }

    /** A rounded card that stacks its children vertically. */
    fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(ctx, CARD, 20, CARD_BORDER)
        val p = dp(ctx, 18)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(ctx, 14) }
    }

    fun cardTitle(ctx: Context, s: String, icon: String) = text(ctx, "$icon  $s", 18f, TEXT, bold = true).apply {
        setPadding(0, 0, 0, dp(ctx, 6))
    }

    private fun pill(ctx: Context, label: String, fill: Int, fg: Int, stroke: Int?, onClick: () -> Unit) =
        TextView(ctx).apply {
            text = label
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(fg)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            val ph = dp(ctx, 16); val pv = dp(ctx, 13)
            setPadding(ph, pv, ph, pv)
            background = RippleDrawable(ColorStateList.valueOf(Color.argb(60, 255, 255, 255)),
                rounded(ctx, fill, 14, stroke), null)
            isClickable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(ctx, 12) }
        }

    fun primaryButton(ctx: Context, label: String, onClick: () -> Unit) = pill(ctx, label, ACCENT, ACCENT_TEXT, null, onClick)

    fun secondaryButton(ctx: Context, label: String, onClick: () -> Unit) =
        pill(ctx, label, Color.TRANSPARENT, TEXT, CARD_BORDER, onClick)

    fun dangerButton(ctx: Context, label: String, onClick: () -> Unit) =
        pill(ctx, label, Color.TRANSPARENT, DANGER, Color.argb(120, 248, 113, 113), onClick)

    /** Small rounded status label, e.g. "Active" / "in 14 h". */
    fun chip(ctx: Context, label: String, color: Int) = TextView(ctx).apply {
        text = label
        textSize = 12f
        setTextColor(color)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val ph = dp(ctx, 10); val pv = dp(ctx, 4)
        setPadding(ph, pv, ph, pv)
        background = rounded(ctx, Color.argb(36, Color.red(color), Color.green(color), Color.blue(color)), 99)
    }

    /** A list row: title (+ optional chip) on the left, an optional small action on the right. */
    fun row(ctx: Context, title: String, chip: View?, action: String?, onAction: (() -> Unit)?): View =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pv = dp(ctx, 10)
            setPadding(0, pv, 0, pv)
            addView(text(ctx, title, 16f, TEXT), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (chip != null) addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(ctx, 10) })
            if (action != null && onAction != null) addView(TextView(ctx).apply {
                text = action
                textSize = 14f
                setTextColor(MUTED)
                val p = dp(ctx, 8)
                setPadding(p, p, 0, p)
                setOnClickListener { onAction() }
            })
        }

    fun divider(ctx: Context) = View(ctx).apply {
        setBackgroundColor(CARD_BORDER)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1))
    }

    /** A small stat tile: big value over a caption. */
    fun stat(ctx: Context, value: String, caption: String, valueColor: Int = TEXT) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(ctx, CARD, 18, CARD_BORDER)
        val p = dp(ctx, 14)
        setPadding(p, p, p, p)
        addView(text(ctx, value, 22f, valueColor, bold = true))
        addView(text(ctx, caption, 13f, MUTED))
    }
}
