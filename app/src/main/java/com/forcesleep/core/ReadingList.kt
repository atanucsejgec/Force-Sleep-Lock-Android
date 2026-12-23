package com.forcesleep.core

/**
 * What the alarm asks to read. The owner's [own] paragraphs take turns, or the built-in ones while there are none.
 * [last] is the place of the last one used; [pick] was chosen by hand and goes first, once.
 */
data class ReadingList(val own: List<String> = emptyList(), val last: Int = -1, val pick: String? = null) {
    private val turns: List<String> get() = own.ifEmpty { Paragraphs.ALL }

    /** For the next alarm. */
    val next: String get() = pick ?: turns[(last + 1).mod(turns.size)]

    /** An alarm has used [next]. */
    fun rung(): ReadingList = copy(last = turns.indexOf(next).takeIf { it >= 0 } ?: last, pick = null)

    fun picked(text: String): ReadingList = copy(pick = text)

    fun added(text: String): ReadingList =
        if (own.isEmpty()) ReadingList(listOf(text)) else copy(own = own + text)

    fun changed(old: String, new: String): ReadingList =
        copy(own = own.map { if (it == old) new else it }, pick = if (pick == old) new else pick)

    fun removed(text: String): ReadingList {
        val i = own.indexOf(text)
        if (i < 0) return this
        return copy(own = own - text, last = if (i <= last) last - 1 else last, pick = pick.takeIf { it != text })
    }
}

/** Rules for a paragraph the owner writes. */
object OwnParagraph {
    /** Long enough to wake up, short enough to read aloud slowly in [WakeRules.READ_TIME]. */
    val WORDS = 30..90

    private val SPACE = Regex("[\\s\\u00A0]+")

    /** One line with single spaces, as it is saved and shown. */
    fun clean(raw: String): String = raw.replace(SPACE, " ").trim()

    /** What is wrong with a [clean] text, or null when it can be saved. */
    fun problem(text: String, others: List<String>): String? {
        val words = ReadMatch.tokens(text).size
        return when {
            text.any { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN } ->
                "Please use English letters. The alarm listens for English."
            words < WORDS.first -> "$words of ${WORDS.first} words. Write ${WORDS.first - words} more."
            words > WORDS.last -> "$words words. The most is ${WORDS.last}, so take out ${words - WORDS.last}."
            text in others -> "You already have this paragraph."
            else -> null
        }
    }
}
