package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingListTest {
    private val all = Paragraphs.ALL
    private val abc = ReadingList(own = listOf("a", "b", "c"))

    /** The texts of the next [n] alarms. */
    private fun ReadingList.alarms(n: Int): List<String> =
        generateSequence(this) { it.rung() }.take(n).map { it.next }.toList()

    // ---- whose turn it is ----
    @Test fun `built-in paragraphs take turns and wrap around`() =
        assertEquals(all + all[0], ReadingList().alarms(31))
    @Test fun `a number saved by an older version keeps its place`() =
        assertEquals(all[5], ReadingList(last = 4).next)
    @Test fun `a bad saved number still gives a paragraph`() {
        assertEquals(all[0], ReadingList(last = 29).next)
        assertEquals(all[29], ReadingList(last = -2).next)
    }
    @Test fun `own paragraphs replace the built-in ones`() =
        assertEquals(listOf("a", "b", "c", "a"), abc.alarms(4))
    @Test fun `a picked one goes first and the turns go on after it`() =
        assertEquals(listOf(all[6], all[7], all[8]), ReadingList(last = 1).picked(all[6]).alarms(3))
    @Test fun `picking a built-in one is for one alarm when there are own ones`() =
        assertEquals(listOf(all[6], "b", "c"), abc.copy(last = 0).picked(all[6]).alarms(3))

    // ---- changing the list ----
    @Test fun `the first own paragraph is used at the next alarm`() {
        val l = ReadingList(last = 12, pick = all[3]).added("a")
        assertEquals(listOf("a"), l.own)
        assertEquals("a", l.next)
    }
    @Test fun `more own paragraphs wait for their turn`() =
        assertEquals(listOf("b", "c", "d", "a"), abc.copy(last = 0).added("d").alarms(4))
    @Test fun `a changed paragraph keeps its place`() =
        assertEquals(listOf("a", "x", "c"), abc.changed("b", "x").alarms(3))
    @Test fun `changing the picked one changes the pick`() =
        assertEquals("x", abc.picked("c").changed("c", "x").next)
    @Test fun `removing one does not skip another`() {
        assertEquals(listOf("c", "b"), abc.copy(last = 1).removed("a").alarms(2))
        assertEquals(listOf("b", "a"), abc.copy(last = 0).removed("c").alarms(2))
    }
    @Test fun `a removed paragraph is not asked again even if it was picked`() =
        assertEquals("a", abc.picked("b").removed("b").next)
    @Test fun `removing the last own one brings the built-in ones back`() =
        assertTrue(ReadingList().added("a").rung().removed("a").next in all)

    // ---- what the owner may write ----
    private fun words(n: Int) = (1..n).joinToString(" ") { "word" } + "."

    @Test fun `thirty to ninety words are fine`() {
        assertNull(OwnParagraph.problem(words(30), emptyList()))
        assertNull(OwnParagraph.problem(words(90), emptyList()))
    }
    @Test fun `too short or too long is not`() {
        assertNotNull(OwnParagraph.problem("", emptyList()))
        assertNotNull(OwnParagraph.problem(words(29), emptyList()))
        assertNotNull(OwnParagraph.problem(words(91), emptyList()))
    }
    @Test fun `the alarm listens for English so other letters are refused`() {
        assertNotNull(OwnParagraph.problem(words(40) + " আমি উঠব", emptyList()))
        assertNull(OwnParagraph.problem(words(40) + " Don’t stop – it’s 6:30! 🙂", emptyList()))
    }
    @Test fun `the same paragraph twice is refused`() =
        assertNotNull(OwnParagraph.problem(words(40), listOf(words(40))))
    @Test fun `line breaks and extra spaces become single spaces`() =
        assertEquals("I get up. I drink water.", OwnParagraph.clean("  I get up.\n\n I  drink\u00A0water. \r\n"))
}
