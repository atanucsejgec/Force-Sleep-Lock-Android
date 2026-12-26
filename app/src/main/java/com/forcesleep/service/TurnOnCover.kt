package com.forcesleep.service

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import com.forcesleep.ui.Ui

/**
 * Covers the screen after a payment until the owner switches Force Sleep back on. Only used without the computer command
 * ([A11ySwitch.SETUP_COMMAND]): the accessibility overlay is gone then, so this one needs "Appear on top".
 */
class TurnOnCover(private val ctx: Context, private val onTurnOn: () -> Unit) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var view: View? = null

    fun show() {
        if (view != null) return
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        if (android.os.Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (android.os.Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = 0 // under the navigation bar too
        val v = build()
        // Fails only if "Appear on top" was taken away; the watchdog's notification still asks for it then.
        if (runCatching { wm.addView(v, lp) }.isSuccess) view = v
    }

    fun hide() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }

    private fun build(): View {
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
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        centered("💳", 64f)
        centered("Turn Force Sleep back on", 28f, bold = true, topDp = 8)
        centered("Your payment pause is over. Tap the button, then Installed apps → Force Sleep → On.", 16f, Ui.MUTED, topDp = 8)
        root.addView(View(ctx), LinearLayout.LayoutParams(1, Ui.dp(ctx, 28)))
        root.addView(Ui.primaryButton(ctx, "Turn on") { hide(); onTurnOn() })
        root.addView(Ui.secondaryButton(ctx, "Open Phone") {
            hide()
            runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        root.post { root.requestFocus() }
        return root
    }
}
