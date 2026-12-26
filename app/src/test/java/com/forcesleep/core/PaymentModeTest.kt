package com.forcesleep.core

import org.junit.Assert.assertEquals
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

    @Test fun `late evening gives full 5 minutes`() =
        assertEquals(i("2026-11-22T23:33"), PaymentMode.endsAt(t("2026-11-22T23:28"), ZoneOffset.UTC, unlockUntil = null))

    @Test fun `block time without unlock gives 5 minutes`() =
        assertEquals(i("2026-11-23T01:05"), PaymentMode.endsAt(t("2026-11-23T01:00"), ZoneOffset.UTC, unlockUntil = null))

    @Test fun `block time with short unlock still gives 5 minutes`() =
        assertEquals(i("2026-11-23T01:05"), PaymentMode.endsAt(t("2026-11-23T01:00"), ZoneOffset.UTC, unlockUntil = i("2026-11-23T01:02")))

    @Test fun `the automatic pause lasts 3 minutes`() =
        assertEquals(i("2026-11-23T01:03"),
            PaymentMode.endsAt(t("2026-11-23T01:00"), ZoneOffset.UTC, unlockUntil = null, length = PaymentMode.AUTO_LENGTH))

    @Test fun `next block start before midnight is tonight`() =
        assertEquals(t("2026-11-22T23:30"), Schedule.nextBlockStart(t("2026-11-22T10:00")))
}
