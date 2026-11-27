package org.example.personalagent.domain

import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.model.time.RemindBefore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DomainValueTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun entryDateRejectsInvalidCalendarDate() {
        assertThrows(IllegalArgumentException::class.java) { EntryDate.of(2026, 2, 30) }
        assertThrows(IllegalArgumentException::class.java) { EntryDate.of(2026, 13, 1) }
        assertThrows(IllegalArgumentException::class.java) { EntryDate.of(2026, 0, 1) }
    }

    @Test
    fun entryDateRoundTripsEpochDay() {
        val date = EntryDate.of(2026, 11, 21)
        assertEquals(LocalDate.of(2026, 11, 21), date.localDate)
        assertEquals(date, EntryDate.ofEpochDay(date.epochDay))
        assertEquals(EntryDate.of(2026, 11, 22), date.plusDays(1))
    }

    @Test
    fun minuteOfDayBounds() {
        assertEquals(0, MinuteOfDay.of(0, 0).value)
        assertEquals(1439, MinuteOfDay.of(23, 59).value)
        assertEquals(14 * 60 + 30, MinuteOfDay.of(14, 30).value)
    }

    @Test
    fun minuteOfDayRejectsOutOfRange() {
        assertThrows(IllegalArgumentException::class.java) { MinuteOfDay.of(24, 0) }
        assertThrows(IllegalArgumentException::class.java) { MinuteOfDay.of(0, 60) }
        assertThrows(IllegalArgumentException::class.java) { MinuteOfDay(-1) }
        assertThrows(IllegalArgumentException::class.java) { MinuteOfDay(1440) }
    }

    @Test
    fun remindBeforeRejectsNegative() {
        assertEquals(0, RemindBefore.ON_TIME.minutes)
        assertThrows(IllegalArgumentException::class.java) { RemindBefore(-1) }
    }

    @Test
    fun absoluteInstantConvertsWithZone() {
        val instant = AbsoluteInstant.of(LocalDateTime.of(2026, 11, 21, 15, 30), zone)
        assertEquals(
            LocalDateTime.of(2026, 11, 21, 15, 30),
            instant.toLocalDateTime(zone)
        )
        assertEquals(
            LocalDateTime.of(2026, 11, 21, 7, 30),
            instant.toLocalDateTime(ZoneId.of("UTC"))
        )
    }
}