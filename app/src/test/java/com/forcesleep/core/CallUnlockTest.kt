package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

class CallUnlockTest {
    private val since = Instant.parse("2026-11-22T18:00:00Z")
    private val longAgo = since - Duration.ofDays(3)
    private val a = TrustedNumber("1111111111", longAgo)
    private val b = TrustedNumber("2222222222", longAgo)
    private val trusted = listOf(a, b)

    private fun rec(number: String, minutesAfter: Long, ringSec: Long, answered: Boolean = false) =
        CallRecord(number, since.plusSeconds(minutesAfter * 60), Duration.ofSeconds(ringSec), answered)

    @Test fun `constants match spec`() {
        assertEquals(3, CallUnlock.MISSED_NEEDED)
        assertEquals(Duration.ofSeconds(15), CallUnlock.MIN_RING)
        assertEquals(Duration.ofMinutes(30), CallUnlock.LENGTH)
        assertEquals(Duration.ofHours(24), TrustedNumber.ACTIVATION_DELAY)
    }

    @Test fun `normalize keeps last ten digits`() {
        assertEquals("1111111111", TrustedNumber.normalize("+91 11111 11111"))
        assertEquals("2222222222", TrustedNumber.normalize("02222222222"))
        assertNull(TrustedNumber.normalize("12345"))
    }

    @Test fun `number becomes active exactly 24 hours after adding`() {
        val n = TrustedNumber("3333333333", since)
        assertFalse(n.isActiveAt(since + Duration.ofHours(23).plusMinutes(59)))
        assertTrue(n.isActiveAt(since + Duration.ofHours(24)))
    }

    @Test fun `one answered call to a trusted number unlocks`() =
        assertTrue(CallUnlock.earned(listOf(rec("+91 22222 22222", 1, 3, answered = true)), since, trusted))

    @Test fun `answered call to another number does not unlock`() =
        assertFalse(CallUnlock.earned(listOf(rec("9999999999", 1, 60, answered = true)), since, trusted))

    @Test fun `three missed calls to the same trusted number unlock`() =
        assertTrue(CallUnlock.earned(List(3) { rec("1111111111", it + 1L, 20) }, since, trusted))

    @Test fun `two missed calls are not enough`() {
        val r = List(2) { rec("1111111111", it + 1L, 20) }
        assertFalse(CallUnlock.earned(r, since, trusted))
        assertEquals(2, CallUnlock.missedCount(r, since, trusted))
    }

    @Test fun `missed calls shorter than 15 seconds do not count`() {
        val r = listOf(rec("1111111111", 1, 20), rec("1111111111", 2, 14), rec("2222222222", 3, 15))
        assertEquals(2, CallUnlock.missedCount(r, since, trusted))
    }

    @Test fun `calls before the window do not count`() {
        val r = listOf(rec("1111111111", -5, 30, answered = true), rec("1111111111", -4, 30), rec("1111111111", 1, 30))
        assertFalse(CallUnlock.earned(r, since, trusted))
        assertEquals(1, CallUnlock.missedCount(r, since, trusted))
    }

    @Test fun `number added tonight does not count until active`() {
        val fresh = TrustedNumber("4444444444", since - Duration.ofHours(1))
        assertFalse(CallUnlock.earned(listOf(rec("4444444444", 5, 10, answered = true)), since, listOf(fresh)))
    }

    @Test fun `call counts once the number became active before the call`() {
        val n = TrustedNumber("4444444444", since - Duration.ofHours(24))
        assertTrue(CallUnlock.earned(listOf(rec("4444444444", 5, 10, answered = true)), since, listOf(n)))
    }

    @Test fun `no trusted numbers means no call unlock`() =
        assertFalse(CallUnlock.earned(listOf(rec("1111111111", 1, 30, answered = true)), since, emptyList()))

    @Test fun `block started at 2330 today when after start`() =
        assertEquals(LocalDateTime.parse("2026-11-22T23:30"), Schedule.blockStartedAt(LocalDateTime.parse("2026-11-22T23:45")))

    @Test fun `block started at 2330 yesterday when after midnight`() =
        assertEquals(LocalDateTime.parse("2026-11-22T23:30"), Schedule.blockStartedAt(LocalDateTime.parse("2026-11-23T03:10")))
}
