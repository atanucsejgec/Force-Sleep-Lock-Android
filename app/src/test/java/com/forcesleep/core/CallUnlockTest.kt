package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

class CallUnlockTest {
    private val since = Instant.parse("2026-11-22T18:00:00Z")
    private fun rec(number: String, minutesAfter: Long, ringSec: Long, answered: Boolean = false) =
        CallRecord(number, since.plusSeconds(minutesAfter * 60), Duration.ofSeconds(ringSec), answered)

    @Test fun `constants match spec`() {
        assertEquals(listOf("1111111111", "2222222222", "3333333333"), CallUnlock.TRUSTED)
        assertEquals(3, CallUnlock.MISSED_NEEDED)
        assertEquals(Duration.ofSeconds(15), CallUnlock.MIN_RING)
        assertEquals(Duration.ofMinutes(30), CallUnlock.LENGTH)
    }

    @Test fun `trusted number matches with country code and spaces`() {
        assertTrue(CallUnlock.isTrusted("+91 90515 36444"))
        assertTrue(CallUnlock.isTrusted("02222222222"))
        assertFalse(CallUnlock.isTrusted("9876543210"))
    }

    @Test fun `one answered call to a trusted number unlocks`() =
        assertTrue(CallUnlock.earned(listOf(rec("3333333333", 1, 3, answered = true)), since))

    @Test fun `answered call to another number does not unlock`() =
        assertFalse(CallUnlock.earned(listOf(rec("9876543210", 1, 60, answered = true)), since))

    @Test fun `three missed calls to the same trusted number unlock`() =
        assertTrue(CallUnlock.earned(List(3) { rec("1111111111", it + 1L, 20) }, since))

    @Test fun `two missed calls are not enough`() {
        val r = List(2) { rec("1111111111", it + 1L, 20) }
        assertFalse(CallUnlock.earned(r, since))
        assertEquals(2, CallUnlock.missedCount(r, since))
    }

    @Test fun `missed calls shorter than 15 seconds do not count`() {
        val r = listOf(rec("1111111111", 1, 20), rec("1111111111", 2, 14), rec("2222222222", 3, 15))
        assertEquals(2, CallUnlock.missedCount(r, since))
        assertFalse(CallUnlock.earned(r, since))
    }

    @Test fun `calls before the window do not count`() {
        val r = listOf(rec("1111111111", -5, 30, answered = true), rec("1111111111", -4, 30), rec("1111111111", 1, 30))
        assertFalse(CallUnlock.earned(r, since))
        assertEquals(1, CallUnlock.missedCount(r, since))
    }

    @Test fun `block started at 2330 today when after start`() =
        assertEquals(LocalDateTime.parse("2026-11-22T23:30"), Schedule.blockStartedAt(LocalDateTime.parse("2026-11-22T23:45")))

    @Test fun `block started at 2330 yesterday when after midnight`() =
        assertEquals(LocalDateTime.parse("2026-11-22T23:30"), Schedule.blockStartedAt(LocalDateTime.parse("2026-11-23T03:10")))
}
