package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadMatchTest {
    // 20 words; the last sentence has 8.
    private val p = "Good morning. I open the window and take a slow breath. Now I am ready to start my day."

    @Test fun `perfect reading passes`() {
        val r = ReadMatch.check(p, "good morning i open the window and take a slow breath now i am ready to start my day")
        assertTrue(r.matched.all { it })
        assertTrue(r.passed)
    }
    @Test fun `silence matches nothing`() {
        val r = ReadMatch.check(p, "")
        assertEquals(0, r.count)
        assertFalse(r.passed)
    }
    @Test fun `needs seventy percent of the words`() = assertEquals(14, ReadMatch.check(p, "").needed)
    @Test fun `some wrong words still pass`() =
        assertTrue(ReadMatch.check(p, "good evening i open the door and take slow bread now i am ready to start my day").passed)
    @Test fun `extra words and repeated lines still pass`() =
        assertTrue(ReadMatch.check(p, "good morning good morning uh i open the i open the window and take a slow breath " +
            "now i am sorry now i am ready to start my day").passed)
    @Test fun `stopping before the last sentence fails even above seventy percent`() {
        val long = "I drink a glass of water and I wash my face with cold water and I stretch my arms and legs. Now my day can start."
        val r = ReadMatch.check(long, "i drink a glass of water and i wash my face with cold water and i stretch my arms and legs")
        assertTrue(r.count >= r.needed)
        assertFalse(r.endReached)
        assertFalse(r.passed)
    }
    @Test fun `only the last sentence fails`() {
        val r = ReadMatch.check(p, "now i am ready to start my day")
        assertTrue(r.endReached)
        assertFalse(r.passed)
    }
    @Test fun `any ending can be passed by reading everything`() = listOf(
        "...", "?!", ".\"", ".)", " .", ". 🙂", "", ",", ". . .").forEach { end ->
        val text = p.dropLast(1) + end
        assertTrue("ends with '$end'", ReadMatch.check(text, text).passed)
        assertFalse("ends with '$end'", ReadMatch.check(text, "good morning i open the window and take a slow breath").endReached)
    }
    @Test fun `without full stops the reader must still reach the end`() {
        val words = ("I get up now and I wash my face and I drink water and I open the window and then I make my bed " +
            "and I walk outside and I look at the sky and I start my work with a happy heart").split(" ")
        val text = words.joinToString(" ")
        assertTrue(ReadMatch.check(text, text).passed)
        val most = ReadMatch.check(text, words.take(words.size * 3 / 4).joinToString(" "))
        assertTrue(most.count >= most.needed)
        assertFalse(most.passed)
    }
    @Test fun `a very short last sentence is not enough to show the end was reached`() {
        val text = "I open the window and I take a slow breath and I drink a glass of water before I start. Get up."
        val heard = "i open the window and i take a slow breath and i drink a glass of water up"
        assertFalse(ReadMatch.check(text, heard).passed)
        assertTrue(ReadMatch.check(text, text).passed)
    }
    @Test fun `words in the wrong order fail`() =
        assertFalse(ReadMatch.check(p, p.lowercase().replace(".", "").split(" ").reversed().joinToString(" ")).passed)
    @Test fun `unrelated speech fails`() =
        assertFalse(ReadMatch.check(p, "please let me sleep for some more time because yesterday was a very long and hard day for me").passed)
    @Test fun `words turn green from the start`() {
        val r = ReadMatch.check(p, "good morning i")
        assertEquals(listOf(true, true, true), r.matched.take(3))
        assertEquals(3, r.count)
    }

    @Test fun `near misses count as the same word`() {
        assertTrue(ReadMatch.similar("window", "windows"))
        assertTrue(ReadMatch.similar("breath", "breathe"))
        assertTrue(ReadMatch.similar("wake", "make"))
    }
    @Test fun `short or very different words do not`() {
        assertFalse(ReadMatch.similar("is", "in"))
        assertFalse(ReadMatch.similar("cup", "cut"))
        assertFalse(ReadMatch.similar("water", "winter"))
    }
    @Test fun `tokens keep their place in the text`() {
        val s = "Don't stop, well-made!"
        val t = ReadMatch.tokens(s)
        assertEquals(listOf("dont", "stop", "well", "made"), t.map { it.word })
        assertEquals("Don't", s.substring(t[0].start, t[0].end))
        assertEquals("made", s.substring(t[3].start, t[3].end))
    }

    // ---- what the recognizer has heard so far ----
    @Test fun `partials replace each other and finals add up`() {
        val t = Transcript()
        t.partial("good"); t.partial("good morning")
        assertEquals("good morning", t.text)
        t.final("good morning"); t.partial("i open")
        assertEquals("good morning i open", t.text)
    }
    @Test fun `words heard before an error are kept`() {
        val t = Transcript()
        t.partial("good morning"); t.sessionEnded(); t.partial("i open")
        assertEquals("good morning i open", t.text)
    }
    @Test fun `a recognizer that starts its partial over does not lose words`() {
        val t = Transcript()
        t.partial("i open the window and take a slow breath"); t.partial("now")
        assertEquals("i open the window and take a slow breath now", t.text)
    }
    @Test fun `an empty final keeps the last partial`() {
        val t = Transcript()
        t.partial("good morning"); t.final("")
        assertEquals("good morning", t.text)
    }
}
