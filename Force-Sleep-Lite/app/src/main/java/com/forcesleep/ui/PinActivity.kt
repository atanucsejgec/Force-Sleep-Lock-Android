package com.forcesleep.ui

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.forcesleep.core.PinAttempts
import com.forcesleep.core.PinRule
import com.forcesleep.core.Protection
import com.forcesleep.data.Store
import com.forcesleep.service.GuardService
import java.time.Duration
import java.time.Instant

/** Asks for the night PIN. Unlocks for 15 minutes, or (with [EXTRA_TURN_OFF]) turns protection off. */
class PinActivity : Activity() {
    private lateinit var store: Store
    private lateinit var input: EditText
    private lateinit var message: TextView
    private val turnOff get() = intent.getBooleanExtra(EXTRA_TURN_OFF, false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        val ctx = this
        input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "PIN"
            gravity = Gravity.CENTER
            textSize = 26f
            letterSpacing = 0.2f
            setTextColor(Ui.TEXT)
            setHintTextColor(Ui.MUTED)
            background = Ui.rounded(ctx, Ui.BG, 14, Ui.CARD_BORDER)
            val p = Ui.dp(ctx, 14)
            setPadding(p, p, p, p)
        }
        message = Ui.text(this, "", 14f, Ui.DANGER).apply { gravity = Gravity.CENTER }
        val card = Ui.card(this).apply {
            addView(input, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(message, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = Ui.dp(ctx, 10) })
            addView(Ui.primaryButton(ctx, if (turnOff) "Turn protection off" else "Unlock for ${PinAttempts.UNLOCK.toMinutes()} min") { submit() })
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.BG)
            val p = Ui.dp(ctx, 28)
            setPadding(p, p, p, p)
            addView(Ui.text(ctx, "🔑", 56f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(Ui.text(ctx, if (turnOff) "Turn off protection" else "Enter PIN", 28f, Ui.TEXT, bold = true)
                .apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(Ui.text(ctx, "Ask the person who set up this phone.", 15f).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(MATCH, WRAP))
            addView(card)
            addView(Ui.secondaryButton(ctx, "Cancel") { finish() })
        })
        @Suppress("DEPRECATION") run {
            window.statusBarColor = Ui.BG
            window.navigationBarColor = Ui.BG
        }
        showLock()
    }

    /** Reopened while still alive (singleTask): rebuild for the new request, with an empty field. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    /** Never keep half-typed digits when leaving the screen. */
    override fun onPause() {
        super.onPause()
        input.setText("")
    }

    private fun showLock(): Boolean {
        val until = store.pinAttempts.lockedUntil?.takeIf { Instant.now().isBefore(it) } ?: return false
        val mins = Duration.between(Instant.now(), until).seconds / 60 + 1
        message.text = "Too many wrong PINs. Try again in $mins min."
        return true
    }

    private fun submit() {
        if (showLock()) { input.setText(""); return }
        val now = Instant.now()
        if (!PinRule.matches(input.text.toString())) {
            store.pinAttempts = store.pinAttempts.failed(now)
            input.setText("")
            if (!showLock()) message.text = "Wrong PIN."
            return
        }
        store.pinAttempts = PinAttempts(0, null)
        if (turnOff) store.protection = Protection.Off
        else {
            store.unlockUntil = now + PinAttempts.UNLOCK
            store.addPinUnlock(now)
        }
        GuardService.instance?.refresh()
        finish()
    }

    companion object {
        const val EXTRA_TURN_OFF = "turn_off"
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
