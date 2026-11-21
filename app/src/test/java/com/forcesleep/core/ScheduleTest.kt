package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ScheduleTest {
    private fun at(s: String) = LocalDateTime.parse("2026-11-22T$s")

    @Test fun `one second before start is not blocked`() = assertFalse(Schedule.isBlockTime(at("23:29:59")))
    @Test fun `start is blocked`() = assertTrue(Schedule.isBlockTime(at("23:30")))
    @Test fun `midnight is blocked`() = assertTrue(Schedule.isBlockTime(at("00:00")))
    @Test fun `one second before end is blocked`() = assertTrue(Schedule.isBlockTime(at("03:59:59")))
    @Test fun `end is not blocked`() = assertFalse(Schedule.isBlockTime(at("04:00")))
    @Test fun `noon is not blocked`() = assertFalse(Schedule.isBlockTime(at("12:00")))

    @Test fun `block before midnight ends next day 4am`() =
        assertEquals(LocalDateTime.parse("2026-11-23T04:00"), Schedule.blockEndsAt(LocalDateTime.parse("2026-11-22T23:45")))

    @Test fun `block after midnight ends same day 4am`() =
        assertEquals(LocalDateTime.parse("2026-11-23T04:00"), Schedule.blockEndsAt(LocalDateTime.parse("2026-11-23T01:00")))
}
