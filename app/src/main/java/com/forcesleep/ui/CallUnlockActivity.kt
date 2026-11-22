package com.forcesleep.ui

import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import com.forcesleep.core.CallUnlock
import com.forcesleep.core.TrustedNumber
import java.time.Duration
import java.time.Instant

/** Manage trusted contacts for the call unlock. */
class CallUnlockActivity : Screen() {
    /** Keeps a half-typed number across the 30-second refresh. */
    private var draft = ""

    override fun build() {
        val nowI = Instant.now()
        backHeader("Call unlock", "Need your phone at night? Call someone you trust.")

        val how = card("How it works", "💡")
        how.addView(Ui.row(this, "Someone picks up", Ui.chip(this, "1 call", Ui.GOOD), null, null))
        how.addView(Ui.divider(this))
        how.addView(Ui.row(this, "Nobody answers (rings ${CallUnlock.MIN_RING.seconds}+ s)",
            Ui.chip(this, "${CallUnlock.MISSED_NEEDED} calls", Ui.WARN), null, null))
        how.addView(Ui.text(this, "Either way the phone unlocks for ${CallUnlock.LENGTH.toMinutes()} minutes. " +
            "Only normal phone calls count, not WhatsApp.", 14f).apply { setPadding(0, Ui.dp(this@CallUnlockActivity, 8), 0, 0) })

        val c = card("Trusted contacts", "📞")
        c.addView(Ui.text(this, "New contacts start working 24 hours after you add them.", 14f))
        val trusted = store.trustedNumbers
        if (trusted.isEmpty()) c.addView(Ui.text(this, "No contacts yet.", 15f, Ui.TEXT)
            .apply { setPadding(0, Ui.dp(this@CallUnlockActivity, 12), 0, 0) })
        trusted.forEachIndexed { i, t ->
            if (i == 0) c.addView(View(this), LinearLayout.LayoutParams(1, Ui.dp(this, 8)))
            if (i > 0) c.addView(Ui.divider(this))
            val chip = if (t.isActiveAt(nowI)) Ui.chip(this, "Active", Ui.GOOD) else {
                val left = Duration.between(nowI, t.addedAt + TrustedNumber.ACTIVATION_DELAY)
                Ui.chip(this, "in %d h %02d m".format(left.toHours(), left.toMinutes() % 60), Ui.WARN)
            }
            c.addView(Ui.row(this, formatNumber(t.digits), chip, "Remove") { store.removeTrusted(t.digits); render() })
        }
        val input = EditText(this).apply {
            hint = "Add a phone number"
            inputType = InputType.TYPE_CLASS_PHONE
            setText(draft)
            setSelection(draft.length)
            setTextColor(Ui.TEXT)
            setHintTextColor(Ui.MUTED)
            textSize = 16f
            background = Ui.rounded(this@CallUnlockActivity, Ui.BG, 14, Ui.CARD_BORDER)
            val p = Ui.dp(this@CallUnlockActivity, 14)
            setPadding(p, p, p, p)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(e: Editable?) { draft = e?.toString() ?: "" }
            })
        }
        c.addView(input, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = Ui.dp(this@CallUnlockActivity, 14) })
        c.addView(Ui.primaryButton(this, "Add contact · active in 24 h") {
            val d = TrustedNumber.normalize(draft)
            if (d != null) { store.addTrusted(d, Instant.now()); draft = "" }
            render()
        })
    }

    private fun formatNumber(d: String) = if (d.length == 10) "${d.substring(0, 5)} ${d.substring(5)}" else d
}
