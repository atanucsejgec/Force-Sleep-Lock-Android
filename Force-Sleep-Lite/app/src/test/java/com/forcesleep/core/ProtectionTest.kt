package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class ProtectionTest {
    private val t = Instant.parse("2026-11-22T10:00:00Z")

    @Test fun `delay is 24 hours`() = assertEquals(Duration.ofHours(24), DISABLE_DELAY)

    @Test fun `pending just before 24h stays pending and active`() {
        val p = Protection.DisablePending(t)
        val now = t + Duration.ofHours(23).plusMinutes(59)
        assertEquals(p, p.effective(now))
        assertTrue(p.isActive(now))
    }

    @Test fun `pending at 24h becomes off and inactive`() {
        val p = Protection.DisablePending(t)
        val now = t + Duration.ofHours(24)
        assertEquals(Protection.Off, p.effective(now))
        assertFalse(p.isActive(now))
    }

    @Test fun `on is active`() = assertTrue(Protection.On.isActive(t))
    @Test fun `off is inactive`() = assertFalse(Protection.Off.isActive(t))
}
