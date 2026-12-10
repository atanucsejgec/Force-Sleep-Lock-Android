package com.forcesleep.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinAttemptsTest {
    @Test fun `lockout after five wrong tries`() {
        val now = java.time.Instant.parse("2026-11-23T20:00:00Z")
        var s = PinAttempts(0, null)
        repeat(4) { s = s.failed(now); assertFalse(s.isLocked(now)) }
        s = s.failed(now)
        assertTrue(s.isLocked(now))
        assertTrue(s.isLocked(now.plusSeconds(299)))
        assertFalse(s.isLocked(now.plusSeconds(300)))
    }
}
