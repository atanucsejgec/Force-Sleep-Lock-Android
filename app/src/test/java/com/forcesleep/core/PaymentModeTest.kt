package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneOffset

class PaymentModeTest {
    private fun t(s: String) = LocalDateTime.parse(s)
    private fun i(s: String) = t(s).toInstant(ZoneOffset.UTC)

    @Test fun `length is 5 minutes`() = assertEquals(Duration.ofMinutes(5), PaymentMode.LENGTH)

    @Test fun `daytime gives 5 minutes`() =
        assertEquals(i("2026-11-22T14:05"), PaymentMode.endsAt(t("2026-11-22T14:00"), ZoneOffset.UTC, unlockUntil = null))

    @Test fun `daytime mode is cut off at 2330`() =
        assertEquals(i("2026-11-22T23:30"), PaymentMode.endsAt(t("2026-11-22T23:28"), ZoneOffset.UTC, unlockUntil = null))

    @Test fun `block time without unlock is refused`() =
        assertNull(PaymentMode.endsAt(t("2026-11-23T01:00"), ZoneOffset.UTC, unlockUntil = null))

    @Test fun `block time with expired unlock is refused`() =
        assertNull(PaymentMode.endsAt(t("2026-11-23T01:00"), ZoneOffset.UTC, unlockUntil = i("2026-11-23T00:59")))

    @Test fun `block time with active unlock gives 5 minutes`() =
        assertEquals(i("2026-11-23T01:05"), PaymentMode.endsAt(t("2026-11-23T01:00"), ZoneOffset.UTC, unlockUntil = i("2026-11-23T01:20")))

    @Test fun `block time mode ends with the unlock`() =
        assertEquals(i("2026-11-23T01:02"), PaymentMode.endsAt(t("2026-11-23T01:00"), ZoneOffset.UTC, unlockUntil = i("2026-11-23T01:02")))

    @Test fun `next block start before midnight is tonight`() =
        assertEquals(t("2026-11-22T23:30"), Schedule.nextBlockStart(t("2026-11-22T10:00")))
}
