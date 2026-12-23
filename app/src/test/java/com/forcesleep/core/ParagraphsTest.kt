package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParagraphsTest {
    /** Speech-to-text may write these as digits ("2 minutes"), so they would never match. */
    private val numbers = setOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "twenty", "thirty", "hundred", "first", "second", "third", "half")

    @Test fun `there are thirty different paragraphs`() {
        assertEquals(30, Paragraphs.ALL.size)
        assertEquals(30, Paragraphs.ALL.toSet().size)
    }
    @Test fun `each can be read in two minutes`() = Paragraphs.ALL.forEachIndexed { i, p ->
        val n = ReadMatch.tokens(p).size
        assertTrue("paragraph $i has $n words", n in 50..70)
    }
    @Test fun `only plain letters and simple punctuation`() = Paragraphs.ALL.forEachIndexed { i, p ->
        assertTrue("paragraph $i", Regex("[A-Za-z ,.]+").matches(p))
        assertTrue("paragraph $i ends with a full stop", p.endsWith("."))
    }
    @Test fun `no number words`() = Paragraphs.ALL.forEachIndexed { i, p ->
        val bad = ReadMatch.tokens(p).map { it.word }.filter { it in numbers }
        assertTrue("paragraph $i has $bad", bad.isEmpty())
    }
    @Test fun `words are easy to say`() = Paragraphs.ALL.forEachIndexed { i, p ->
        val bad = ReadMatch.tokens(p).map { it.word }.filter { it.length > 10 }
        assertTrue("paragraph $i has $bad", bad.isEmpty())
    }
    @Test fun `each passes when read perfectly and fails without its last sentence`() = Paragraphs.ALL.forEachIndexed { i, p ->
        assertTrue("paragraph $i", ReadMatch.check(p, p).passed)
        val withoutEnd = p.dropLast(1).substringBeforeLast(".")
        assertTrue("paragraph $i", !ReadMatch.check(p, withoutEnd).passed)
    }
    @Test fun `they take turns and wrap around`() {
        assertEquals(0, Paragraphs.next(-1))
        assertEquals(5, Paragraphs.next(4))
        assertEquals(0, Paragraphs.next(29))
    }
    @Test fun `a bad saved number still gives a paragraph`() {
        assertEquals(Paragraphs.ALL[0], Paragraphs.get(30))
        assertEquals(Paragraphs.ALL[29], Paragraphs.get(-1))
    }
}
