package com.forcesleep.core

/** How much of a paragraph was read. [matched] has one entry per word, in [ReadMatch.tokens] order. */
data class ReadResult(val matched: List<Boolean>, val needed: Int, val endReached: Boolean) {
    val count: Int get() = matched.count { it }
    val passed: Boolean get() = count >= needed && endReached
}

/**
 * Forgiving comparison of what was heard with what should be read: wrong, extra, skipped and
 * repeated words are fine as long as enough words come in order and the last sentence is reached.
 */
object ReadMatch {
    private const val PASS_PERCENT = 70

    /** How many words show that the end was reached: the last sentence, but never fewer or more than this. */
    private val END_WORDS = 5..15

    /** A plain lower-case word and where it stands in the text. */
    data class Token(val word: String, val start: Int, val end: Int)

    private val WORD = Regex("[\\p{L}\\p{N}]+(?:['’][\\p{L}\\p{N}]+)*")

    fun tokens(text: String): List<Token> = WORD.findAll(text).map {
        Token(it.value.lowercase().replace("'", "").replace("’", ""), it.range.first, it.range.last + 1)
    }.toList()

    /** Equal, or nearly equal: 1 letter off in words of 4-5 letters, 2 in longer ones. */
    fun similar(a: String, b: String): Boolean {
        if (a == b) return true
        val allowed = when (minOf(a.length, b.length)) {
            in 0..3 -> return false
            in 4..5 -> 1
            else -> 2
        }
        return kotlin.math.abs(a.length - b.length) <= allowed && distance(a, b) <= allowed
    }

    fun check(paragraph: String, heard: String): ReadResult {
        val want = tokens(paragraph)
        val matched = align(want.map { it.word }, tokens(heard).map { it.word })
        val end = matched.takeLast(endSize(paragraph, want))
        return ReadResult(
            matched,
            needed = (want.size * PASS_PERCENT + 99) / 100,
            endReached = end.isNotEmpty() && end.count { it } * 2 >= end.size,
        )
    }

    private fun endSize(paragraph: String, want: List<Token>): Int {
        val last = want.lastOrNull() ?: return 0
        val start = paragraph.lastIndexOfAny(charArrayOf('.', '!', '?'), startIndex = last.start) + 1
        return want.count { it.start >= start }.coerceIn(END_WORDS)
    }

    /** Longest common subsequence; of equally long ones, the one that matches the earliest words. */
    private fun align(want: List<String>, heard: List<String>): List<Boolean> {
        val same = Array(want.size) { i -> BooleanArray(heard.size) { j -> similar(want[i], heard[j]) } }
        val best = Array(want.size + 1) { IntArray(heard.size + 1) }
        for (i in want.indices.reversed()) for (j in heard.indices.reversed())
            best[i][j] = if (same[i][j]) best[i + 1][j + 1] + 1 else maxOf(best[i + 1][j], best[i][j + 1])
        val out = BooleanArray(want.size)
        var i = 0
        var j = 0
        while (i < want.size && j < heard.size) when {
            same[i][j] -> { out[i] = true; i++; j++ }
            best[i][j + 1] == best[i][j] -> j++
            else -> i++
        }
        return out.toList()
    }

    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val row = IntArray(b.length + 1)
            row[0] = i
            for (j in 1..b.length)
                row[j] = minOf(prev[j] + 1, row[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = row
        }
        return prev[b.length]
    }
}

/**
 * Everything heard in one round. The recognizer stops at every pause and is started again, so its
 * results have to be added up. Keeping a few words twice is harmless: [ReadMatch] ignores extras.
 */
class Transcript {
    private val done = StringBuilder()
    private var current = ""

    val text: String get() = "$done $current".trim()

    fun partial(s: String) {
        if (restarted(s)) sessionEnded()
        current = s
    }

    fun final(s: String) {
        if (s.isBlank() || restarted(s)) sessionEnded()
        current = s
        sessionEnded()
    }

    /** The recognizer stopped: keep what it had heard so far. */
    fun sessionEnded() {
        if (current.isNotBlank()) done.append(' ').append(current.trim())
        current = ""
    }

    /** Some recognizers silently begin a new sentence, and the text suddenly gets much shorter. */
    private fun restarted(s: String): Boolean {
        val before = ReadMatch.tokens(current).size
        return before >= 4 && ReadMatch.tokens(s).size * 2 < before
    }
}
