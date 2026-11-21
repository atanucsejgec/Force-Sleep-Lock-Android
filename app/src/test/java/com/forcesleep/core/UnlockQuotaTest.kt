package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime

class UnlockQuotaTest {
    private fun t(s: String) = LocalDateTime.parse(s)

    @Test fun `constants match spec`() {
        assertEquals(2, UnlockQuota.MAX_PER_WEEK)
        assertEquals(Duration.ofMinutes(10), UnlockQuota.WAIT)
        assertEquals(Duration.ofMinutes(10), UnlockQuota.UNLOCK)
    }

    @Test fun `week of a sunday starts previous monday`() =
        assertEquals(t("2026-11-16T00:00"), UnlockQuota.weekStart(t("2026-11-22T23:50")))

    @Test fun `week of a monday starts that monday`() =
        assertEquals(t("2026-11-23T00:00"), UnlockQuota.weekStart(t("2026-11-23T00:10")))

    @Test fun `sunday unlock does not count in next week`() =
        assertEquals(2, UnlockQuota.unlocksLeft(listOf(t("2026-11-22T23:50")), t("2026-11-23T00:10")))

    @Test fun `two unlocks this week leave none`() =
        assertEquals(0, UnlockQuota.unlocksLeft(listOf(t("2026-11-23T00:10"), t("2026-11-25T01:00")), t("2026-11-25T02:00")))

    @Test fun `empty log leaves two`() =
        assertEquals(2, UnlockQuota.unlocksLeft(emptyList(), t("2026-11-25T02:00")))
}
