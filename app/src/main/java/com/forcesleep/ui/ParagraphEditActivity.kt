package com.forcesleep.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import com.forcesleep.core.OwnParagraph
import com.forcesleep.core.ReadMatch
import com.forcesleep.data.Store

/** Write a paragraph for the alarm, or change or delete one. */
class ParagraphEditActivity : Activity() {
    private lateinit var store: Store
    private lateinit var field: EditText
    private lateinit var status: TextView
    private lateinit var save: TextView
    /** The paragraph being changed; null for a new one. */
    private val old by lazy { intent.getStringExtra(OLD) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        if (Build.VERSION.SDK_INT >= 33)
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
        }
        Ui.applyKeyboardPadding(root, 18)
        root.addView(LinearLayout(this).apply {
            addView(link("‹  Back", Ui.MUTED) { back() })
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            if (old != null) addView(link("Delete", Ui.DANGER) { askDelete() })
        })
        // This part scrolls, so with large text the keyboard doesn't squeeze the field.
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { isFillViewport = true; addView(page) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        page.addView(Ui.text(this, if (old == null) "Write a paragraph" else "Edit paragraph", 28f, Ui.TEXT, bold = true))
        page.addView(Ui.text(this, "Use easy English words. Numbers and names are often misheard.", 15f))
        field = EditText(this).apply {
            id = FIELD // a fixed id, so Android keeps the text when it rebuilds the screen
            hint = "I am awake now. I will…"
            textSize = 18f
            setTextColor(Ui.TEXT)
            setHintTextColor(Ui.MUTED)
            background = Ui.rounded(context, Ui.CARD, 14, Ui.ACCENT)
            val p = Ui.dp(context, 14)
            setPadding(p, p, p, p)
            gravity = Gravity.TOP
            minLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            filters = arrayOf(InputFilter.LengthFilter(MAX_CHARS))
            setText(old ?: "")
            setSelection(length())
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(e: Editable?) = check()
            })
        }
        page.addView(field, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            .apply { topMargin = Ui.dp(this@ParagraphEditActivity, 14) })
        status = Ui.text(this, "", 14f).apply { setPadding(0, Ui.dp(context, 10), 0, 0) }
        root.addView(status)
        save = Ui.primaryButton(this, "Save paragraph") { save() }
        root.addView(save)
        setContentView(root)
        @Suppress("DEPRECATION") run {
            window.statusBarColor = Ui.BG
            window.navigationBarColor = Ui.BG
        }
        field.requestFocus()
        check()
    }

    private fun link(label: String, color: Int, onClick: () -> Unit) = Ui.text(this, label, 16f, color).apply {
        gravity = Gravity.CENTER_VERTICAL
        minHeight = Ui.dp(context, 48)
        setPadding(0, 0, Ui.dp(context, 8), 0)
        setOnClickListener { onClick() }
    }

    private fun text() = OwnParagraph.clean(field.text.toString())

    private fun check() {
        val problem = OwnParagraph.problem(text(), store.reading.own.filter { it != old })
        status.text = problem ?: "${ReadMatch.tokens(text()).size} words. Good."
        status.setTextColor(if (problem == null) Ui.GOOD else Ui.WARN)
        save.isEnabled = problem == null
        save.alpha = if (problem == null) 1f else 0.4f
    }

    private fun save() {
        val before = old
        store.reading = store.reading.run { if (before == null) added(text()) else changed(before, text()) }
        finish()
    }

    private fun askDelete() {
        AlertDialog.Builder(this).setMessage("Delete this paragraph?")
            .setPositiveButton("Delete") { _, _ -> store.reading = store.reading.removed(old!!); finish() }
            .setNegativeButton("Keep it", null).show()
    }

    @SuppressLint("GestureBackNavigation") // Android 13+ uses the callback registered in onCreate
    @Deprecated("Android 12 and older")
    override fun onBackPressed() = back()

    private fun back() {
        if (text() == (old ?: "")) { finish(); return }
        AlertDialog.Builder(this).setMessage("Leave without saving?")
            .setPositiveButton("Leave") { _, _ -> finish() }
            .setNegativeButton("Keep writing", null).show()
    }

    companion object {
        private const val OLD = "old"
        private const val FIELD = 1
        /** Far more than [OwnParagraph.WORDS] needs; stops a whole book being pasted. */
        private const val MAX_CHARS = 3000

        fun intent(ctx: Context, old: String?): Intent =
            Intent(ctx, ParagraphEditActivity::class.java).putExtra(OLD, old)
    }
}
