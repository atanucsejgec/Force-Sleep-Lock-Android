package com.forcesleep.ui

import android.app.AlertDialog
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.forcesleep.core.OwnParagraph
import com.forcesleep.core.Paragraphs
import com.forcesleep.core.ReadingList

/** Choose what the next alarm asks to read, or write it. */
class ParagraphsActivity : Screen() {

    override fun build() {
        val r = store.reading
        backHeader("Paragraph", "What the alarm asks you to read aloud.")
        card("Next alarm", "⏰").addView(Ui.text(this, r.next, 16f, Ui.TEXT))
        card("Your paragraphs", "✍️").apply {
            addView(Ui.text(this@ParagraphsActivity,
                if (r.own.isEmpty()) "Write your own, ${OwnParagraph.WORDS.first} to ${OwnParagraph.WORDS.last} words. " +
                    "Then the alarm uses only yours."
                else "The alarm uses only these, one after the other."))
            rows(this, r, r.own)
            addView(Ui.primaryButton(this@ParagraphsActivity, "Write a paragraph") {
                open(ParagraphEditActivity.intent(this@ParagraphsActivity, null))
            })
        }
        card("Ready-made paragraphs", "📖").apply {
            addView(Ui.text(this@ParagraphsActivity,
                if (r.own.isEmpty()) "The alarm uses these, one after the other. Tap one to use it next."
                else "Not used while you have your own. Tap one to use it for one alarm."))
            rows(this, r, Paragraphs.ALL)
        }
    }

    private fun rows(card: LinearLayout, r: ReadingList, texts: List<String>) = texts.forEachIndexed { i, text ->
        if (i > 0) card.addView(Ui.divider(this))
        card.addView(row(text, isNext = text == r.next))
    }

    private fun row(text: String, isNext: Boolean): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = Ui.dp(this@ParagraphsActivity, 48)
        val v = Ui.dp(this@ParagraphsActivity, 12)
        setPadding(0, v, 0, v)
        addView(Ui.text(this@ParagraphsActivity, text, 15f, Ui.TEXT).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        if (isNext) addView(Ui.chip(this@ParagraphsActivity, "Next", Ui.GOOD),
            LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = Ui.dp(this@ParagraphsActivity, 10) })
        setOnClickListener { show(text) }
    }

    /** The whole text, with what can be done with it. */
    private fun show(text: String) {
        val r = store.reading
        AlertDialog.Builder(this).setMessage(text).setNegativeButton("Close", null).apply {
            if (text != r.next) setPositiveButton("Use for next alarm") { _, _ ->
                store.reading = store.reading.picked(text)
                render()
            }
            if (text in r.own) setNeutralButton("Edit") { _, _ ->
                open(ParagraphEditActivity.intent(this@ParagraphsActivity, text))
            }
        }.show()
    }
}
