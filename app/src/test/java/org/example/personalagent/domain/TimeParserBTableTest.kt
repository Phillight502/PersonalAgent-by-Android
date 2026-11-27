package org.example.personalagent.domain

import org.example.personalagent.domain.time.ClarifyReason
import org.example.personalagent.domain.time.TimeParseResult
import org.example.personalagent.domain.time.TimeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@RunWith(Parameterized::class)
class TimeParserParseTest(
    private val input: String,
    private val expectedDate: LocalDate?,
    private val expectedStart: LocalTime?,
    private val expectedEnd: LocalTime?
) {
    @Test
    fun parsesAccordingToBTable() {
        val result = TimeParser.parse(input, REFERENCE)
        assertTrue("expected parsed for $input but was $result", result is TimeParseResult.Parsed)
        result as TimeParseResult.Parsed
        assertEquals(expectedDate, result.date)
        assertEquals(expectedStart, result.start)
        assertEquals(expectedEnd, result.end)
    }

    companion object {
        private val REFERENCE = LocalDateTime.of(2026, 11, 21, 10, 0)

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun data(): List<Array<Any?>> = listOf(
            arrayOf("今天", LocalDate.of(2026, 11, 21), null, null),
            arrayOf("今日", LocalDate.of(2026, 11, 21), null, null),
            arrayOf("明天", LocalDate.of(2026, 11, 22), null, null),
            arrayOf("明日", LocalDate.of(2026, 11, 22), null, null),
            arrayOf("后天", LocalDate.of(2026, 11, 23), null, null),
            arrayOf("大后天", LocalDate.of(2026, 11, 24), null, null),
            arrayOf("2026-09-18", LocalDate.of(2026, 9, 18), null, null),
            arrayOf("2026/9/18", LocalDate.of(2026, 9, 18), null, null),
            arrayOf("2026.9.18", LocalDate.of(2026, 9, 18), null, null),
            arrayOf("2026年9月18日", LocalDate.of(2026, 9, 18), null, null),
            arrayOf("9月18日", LocalDate.of(2026, 9, 18), null, null),
            arrayOf("9/18", LocalDate.of(2026, 9, 18), null, null),
            arrayOf("15:30", null, LocalTime.of(15, 30), null),
            arrayOf("3:05", null, LocalTime.of(3, 5), null),
            arrayOf("3点半", null, LocalTime.of(3, 30), null),
            arrayOf("3点05", null, LocalTime.of(3, 5), null),
            arrayOf("下午3点", null, LocalTime.of(15, 0), null),
            arrayOf("晚上8点半", null, LocalTime.of(20, 30), null),
            arrayOf("上午9:30", null, LocalTime.of(9, 30), null),
            arrayOf("凌晨1点", null, LocalTime.of(1, 0), null),
            arrayOf("傍晚6点", null, LocalTime.of(18, 0), null),
            arrayOf("中午12点", null, LocalTime.of(12, 0), null),
            arrayOf("中午1点", null, LocalTime.of(13, 0), null),
            arrayOf("下午12点半", null, LocalTime.of(12, 30), null),
            arrayOf("23:00-01:00", null, LocalTime.of(23, 0), LocalTime.of(1, 0)),
            arrayOf("下午3点开会", null, LocalTime.of(15, 0), null)
        )
    }
}

@RunWith(Parameterized::class)
class TimeParserClarifyTest(
    private val input: String,
    private val expectedReason: ClarifyReason
) {
    @Test
    fun clarifiesAccordingToBTable() {
        val result = TimeParser.parse(input, REFERENCE)
        assertTrue("expected clarify for $input but was $result", result is TimeParseResult.Clarify)
        assertEquals(expectedReason, (result as TimeParseResult.Clarify).reason)
    }

    companion object {
        private val REFERENCE = LocalDateTime.of(2026, 11, 21, 10, 0)

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun data(): List<Array<Any>> = listOf(
            arrayOf("2月30日", ClarifyReason.INVALID_DATE),
            arrayOf("13月1日", ClarifyReason.INVALID_DATE),
            arrayOf("三点", ClarifyReason.CHINESE_NUMERAL_TIME),
            arrayOf("十点", ClarifyReason.CHINESE_NUMERAL_TIME),
            arrayOf("25点", ClarifyReason.INVALID_TIME),
            arrayOf("下周五", ClarifyReason.RELATIVE_WEEK_MONTH)
        )
    }
}

class TimeParserReferenceTest {
    @Test
    fun relativeDayCrossesYearFromExplicitReference() {
        val result = TimeParser.parse(
            "明天",
            LocalDateTime.of(2026, 12, 31, 10, 0)
        )
        assertTrue(result is TimeParseResult.Parsed)
        assertEquals(LocalDate.of(2027, 1, 1), (result as TimeParseResult.Parsed).date)
    }

    @Test
    fun pastFlagUsesReferenceTime() {
        val result = TimeParser.parse(
            "上午9点",
            LocalDateTime.of(2026, 11, 21, 10, 0)
        )
        assertTrue(result is TimeParseResult.Parsed)
        assertTrue((result as TimeParseResult.Parsed).isPast)
    }
}