package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime

class WakeAlarmTest {
    private val six = LocalTime.of(6, 30)
    private fun at(day: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, day, h, m) // 21 Dec 2026 is a Monday
    private val t0: Instant = Instant.parse("2026-12-23T01:00:00Z")
    private fun min(m: Long) = t0.plusSeconds(m * 60)
    private val TEXT = "I am awake. I get up now | and | start my day."

    // ---- next ring ----
    @Test fun `off means no ring`() = assertNull(WakeConfig(false, six, setOf(MONDAY)).nextRing(at(21, 5, 0)))
    @Test fun `one-time alarm rings later today`() =
        assertEquals(at(21, 6, 30), WakeConfig(true, six, emptySet()).nextRing(at(21, 5, 0)))
    @Test fun `one-time alarm rings tomorrow when the time has passed`() =
        assertEquals(at(22, 6, 30), WakeConfig(true, six, emptySet()).nextRing(at(21, 23, 45)))
    @Test fun `at the exact alarm minute the next ring is not now`() =
        assertEquals(at(22, 6, 30), WakeConfig(true, six, emptySet()).nextRing(at(21, 6, 30)))
    @Test fun `weekday alarm skips to the next chosen day`() =
        assertEquals(at(23, 6, 30), WakeConfig(true, six, setOf(WEDNESDAY, FRIDAY)).nextRing(at(21, 5, 0)))
    @Test fun `same weekday already passed waits a week`() =
        assertEquals(at(28, 6, 30), WakeConfig(true, six, setOf(MONDAY)).nextRing(at(21, 7, 0)))

    // ---- session ----
    @Test fun `starts ringing without a deadline`() {
        val s = WakeRules.start(t0, TEXT)
        assertEquals(WakeSession(t0, WakePhase.RINGING, null, TEXT, 0), s)
    }
    @Test fun `stop gives two minutes to read`() {
        val s = WakeRules.stopPressed(WakeRules.start(t0, TEXT), min(1))
        assertEquals(WakePhase.READING, s.phase)
        assertEquals(min(3), s.deadline)
    }
    @Test fun `stop does nothing while already reading`() {
        val s = WakeRules.stopPressed(WakeRules.start(t0, TEXT), t0)
        assertEquals(s, WakeRules.stopPressed(s, min(1)))
    }
    @Test fun `still reading just before the deadline`() {
        val s = WakeRules.stopPressed(WakeRules.start(t0, TEXT), t0)
        assertEquals(s, WakeRules.tick(s, min(2).minusMillis(1)))
    }
    @Test fun `rings again at the deadline with the same paragraph`() {
        val s = WakeRules.stopPressed(WakeRules.start(t0, TEXT), t0)
        assertEquals(WakeSession(t0, WakePhase.RINGING, null, TEXT, 1), WakeRules.tick(s, min(2)))
    }
    @Test fun `typing gives five minutes`() {
        val s = WakeRules.startTyping(WakeRules.stopPressed(WakeRules.start(t0, TEXT), t0), min(1))
        assertEquals(WakePhase.TYPING, s.phase)
        assertEquals(min(6), s.deadline)
    }
    @Test fun `typing cannot be restarted for more time`() {
        val s = WakeRules.startTyping(WakeRules.stopPressed(WakeRules.start(t0, TEXT), t0), min(1))
        assertEquals(s, WakeRules.startTyping(s, min(4)))
    }
    @Test fun `typing cannot silence a ringing alarm`() {
        val s = WakeRules.start(t0, TEXT)
        assertEquals(s, WakeRules.startTyping(s, min(1)))
    }
    @Test fun `typing too slowly rings again`() {
        val s = WakeRules.startTyping(WakeRules.stopPressed(WakeRules.start(t0, TEXT), t0), t0)
        assertEquals(WakePhase.RINGING, WakeRules.tick(s, min(5))!!.phase)
    }
    @Test fun `after a phone call it rings again without counting a failed round`() {
        val s = WakeRules.afterCall(WakeRules.stopPressed(WakeRules.start(t0, TEXT), t0))
        assertEquals(WakeSession(t0, WakePhase.RINGING, null, TEXT, 0), s)
    }
    @Test fun `gives up after sixty minutes of ringing`() {
        val s = WakeRules.start(t0, TEXT)
        assertEquals(s, WakeRules.tick(s, min(59)))
        assertNull(WakeRules.tick(s, min(60)))
    }
    @Test fun `a reading in progress may finish after sixty minutes`() {
        val s = WakeRules.stopPressed(WakeRules.start(t0, TEXT), min(59))
        assertEquals(s, WakeRules.tick(s, min(60)))
        assertNull(WakeRules.tick(s, min(61)))
    }
    @Test fun `typing is offered when speech is broken or after two failed rounds`() {
        assertFalse(WakeRules.canType(speechBroken = false, failedRounds = 0))
        assertFalse(WakeRules.canType(speechBroken = false, failedRounds = 1))
        assertTrue(WakeRules.canType(speechBroken = false, failedRounds = 2))
        assertTrue(WakeRules.canType(speechBroken = true, failedRounds = 0))
    }
    @Test fun `session survives saving`() {
        val ringing = WakeRules.start(t0, TEXT)
        val reading = WakeRules.stopPressed(ringing.copy(failedRounds = 3), t0)
        assertEquals(ringing, WakeSession.decode(ringing.encode()))
        assertEquals(reading, WakeSession.decode(reading.encode()))
    }
    @Test fun `an alarm saved by version 1_1_0 goes on after the update`() =
        assertEquals(WakeSession(t0, WakePhase.READING, min(2), Paragraphs.ALL[7], 1),
            WakeSession.decode("${t0.toEpochMilli()}|READING|${min(2).toEpochMilli()}|7|1"))
    @Test fun `missing or damaged saved session is ignored`() {
        assertNull(WakeSession.decode(null))
        assertNull(WakeSession.decode(""))
        assertNull(WakeSession.decode("1|NOPE||2|0"))
    }
}
