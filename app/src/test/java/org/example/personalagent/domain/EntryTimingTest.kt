package org.example.personalagent.domain

import org.example.personalagent.domain.board.EntryTiming
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class EntryTimingTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 11, 21)
    private val now = AbsoluteInstant.of(LocalDateTime.of(2026, 11, 21, 12, 0), zone)

    private fun entry(
        category: EntryCategory = EntryCategory.SCHEDULE,
        start: Int? = 600,
        end: Int? = 660,
        allDay: Boolean = false,
        date: LocalDate = today
    ) = Entry(
        id = "e1",
        category = category,
        title = "测试",
        date = EntryDate.of(date),
        startTime = start?.let { MinuteOfDay(it) },
        endTime = end?.let { MinuteOfDay(it) },
        allDay = allDay,
        createdAt = AbsoluteInstant(0),
        updatedAt = AbsoluteInstant(0)
    )

    @Test
    fun endedScheduleOnTodayIsPast() {
        assertTrue(EntryTiming.isPast(entry(start = 600, end = 660), EntryDate.of(today), today, now, zone))
    }

    @Test
    fun futureScheduleOnTodayIsNotPast() {
        assertFalse(EntryTiming.isPast(entry(start = 840, end = 900), EntryDate.of(today), today, now, zone))
    }

    @Test
    fun scheduleWithoutEndUsesDefaultHour() {
        assertTrue(EntryTiming.isPast(entry(start = 600, end = null), EntryDate.of(today), today, now, zone))
        assertFalse(EntryTiming.isPast(entry(start = 700, end = null), EntryDate.of(today), today, now, zone))
    }

    @Test
    fun todoDeadlineDecidesPast() {
        assertTrue(
            EntryTiming.isPast(
                entry(category = EntryCategory.TODO, start = 600, end = null),
                EntryDate.of(today), today, now, zone
            )
        )
        assertFalse(
            EntryTiming.isPast(
                entry(category = EntryCategory.TODO, start = 840, end = null),
                EntryDate.of(today), today, now, zone
            )
        )
    }

    @Test
    fun allDayAndTimelessNeverShowCheck() {
        assertFalse(
            EntryTiming.isPast(
                entry(category = EntryCategory.SCHEDULE, start = 600, allDay = true),
                EntryDate.of(today), today, now, zone
            )
        )
        assertFalse(
            EntryTiming.isPast(
                entry(category = EntryCategory.SCHEDULE, start = null, end = null),
                EntryDate.of(today), today, now, zone
            )
        )
    }

    @Test
    fun planAndWishNeverShowCheck() {
        assertFalse(
            EntryTiming.isPast(
                entry(category = EntryCategory.PLAN, start = 600, end = 660),
                EntryDate.of(today), today, now, zone
            )
        )
        assertFalse(
            EntryTiming.isPast(
                entry(category = EntryCategory.WISH, start = 600, end = 660),
                EntryDate.of(today), today, now, zone
            )
        )
    }

    @Test
    fun pastDateWithFixedTimeIsPast() {
        val yesterday = today.minusDays(1)
        assertTrue(
            EntryTiming.isPast(
                entry(category = EntryCategory.TODO, start = 600, end = null, date = yesterday),
                EntryDate.of(yesterday), today, now, zone
            )
        )
        assertFalse(
            EntryTiming.isPast(
                entry(category = EntryCategory.TODO, start = 600, allDay = true, date = yesterday),
                EntryDate.of(yesterday), today, now, zone
            )
        )
    }

    @Test
    fun futureDateIsNotPast() {
        val tomorrow = today.plusDays(1)
        assertFalse(
            EntryTiming.isPast(
                entry(start = 600, end = 660, date = tomorrow),
                EntryDate.of(tomorrow), today, now, zone
            )
        )
    }
}