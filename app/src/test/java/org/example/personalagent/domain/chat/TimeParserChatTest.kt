package org.example.personalagent.domain.chat

import org.example.personalagent.domain.time.ClarifyReason
import org.example.personalagent.domain.time.TimeParseResult
import org.example.personalagent.domain.time.TimeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class TimeParserChatTest {
    private val reference = LocalDateTime.of(2026, 11, 21, 10, 0)

    @Test
    fun parsesChineseHourWithPeriod() {
        val result = TimeParser.parse("下午两点半", reference)
        assertTrue(result is TimeParseResult.Parsed)
        result as TimeParseResult.Parsed
        assertEquals(LocalTime.of(14, 30), result.start)
    }

    @Test
    fun parsesChineseHourFourOClock() {
        val result = TimeParser.parse("下午四点", reference)
        assertTrue(result is TimeParseResult.Parsed)
        result as TimeParseResult.Parsed
        assertEquals(LocalTime.of(16, 0), result.start)
    }

    @Test
    fun parsesChineseHourWithExplicitDate() {
        val result = TimeParser.parse("后天下午两点半", reference)
        assertTrue(result is TimeParseResult.Parsed)
        result as TimeParseResult.Parsed
        assertEquals(LocalDate.of(2026, 11, 23), result.date)
        assertEquals(LocalTime.of(14, 30), result.start)
    }

    @Test
    fun parsesTonightAsTodayEveningAndFlagsPast() {
        val result = TimeParser.parse(
            "今晚8点",
            LocalDateTime.of(2026, 11, 21, 21, 0)
        )
        assertTrue(result is TimeParseResult.Parsed)
        result as TimeParseResult.Parsed
        assertEquals(LocalDate.of(2026, 11, 21), result.date)
        assertEquals(LocalTime.of(20, 0), result.start)
        assertTrue(result.isPast)
    }

    @Test
    fun bareChineseHourStillNeedsClarification() {
        val result = TimeParser.parse("三点", reference)
        assertTrue(result is TimeParseResult.Clarify)
        assertEquals(
            ClarifyReason.CHINESE_NUMERAL_TIME,
            (result as TimeParseResult.Clarify).reason
        )
    }

    @Test
    fun parsesOneHourLater() {
        val result = TimeParser.parse("一小时后", reference)
        assertTrue(result is TimeParseResult.Parsed)
        result as TimeParseResult.Parsed
        assertEquals(LocalDate.of(2026, 11, 21), result.date)
        assertEquals(LocalTime.of(11, 0), result.start)
        assertFalse(result.isPast)
    }

    @Test
    fun parsesHalfHourLater() {
        val result = TimeParser.parse("半小时后", reference)
        assertTrue(result is TimeParseResult.Parsed)
        result as TimeParseResult.Parsed
        assertEquals(LocalDate.of(2026, 11, 21), result.date)
        assertEquals(LocalTime.of(10, 30), result.start)
    }

    @Test
    fun parsesNinetyMinutesLater() {
        val result = TimeParser.parse("一个半小时后", reference)
        assertTrue(result is TimeParseResult.Parsed)
        result as TimeParseResult.Parsed
        assertEquals(LocalDate.of(2026, 11, 21), result.date)
        assertEquals(LocalTime.of(11, 30), result.start)
    }

    @Test
    fun relativeDurationCrossesMidnight() {
        val result = TimeParser.parse(
            "一小时后",
            LocalDateTime.of(2026, 11, 21, 23, 30)
        )
        assertTrue(result is TimeParseResult.Parsed)
        result as TimeParseResult.Parsed
        assertEquals(LocalDate.of(2026, 11, 22), result.date)
        assertEquals(LocalTime.of(0, 30), result.start)
    }

    @Test
    fun periodWithoutClockNeedsSpecificHour() {
        val result = TimeParser.parse("早上", reference)
        assertTrue(result is TimeParseResult.Clarify)
        assertEquals(
            ClarifyReason.MISSING_CLOCK,
            (result as TimeParseResult.Clarify).reason
        )
    }
}