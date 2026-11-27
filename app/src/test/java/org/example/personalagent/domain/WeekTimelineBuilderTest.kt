package org.example.personalagent.domain

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.week.WeekDayPart
import org.example.personalagent.domain.week.WeekTimelineBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WeekTimelineBuilderTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val saturday = LocalDate.of(2026, 11, 21)
    private val weekStart = WeekTimelineBuilder.weekStart(EntryDate.of(saturday))

    private fun entry(
        id: String,
        day: LocalDate?,
        start: Int?,
        end: Int?,
        category: EntryCategory = EntryCategory.SCHEDULE,
        location: String? = null
    ) = Entry(
        id = id,
        category = category,
        title = id,
        date = day?.let { EntryDate.of(it) },
        startTime = start?.let { MinuteOfDay(it) },
        endTime = end?.let { MinuteOfDay(it) },
        location = location,
        createdAt = AbsoluteInstant(0),
        updatedAt = AbsoluteInstant(0)
    )

    @Test
    fun weekStartsOnMonday() {
        assertEquals(LocalDate.of(2026, 11, 16), weekStart.localDate)
    }

    @Test
    fun buildsSevenDaysAndScalesPositions() {
        val timeline = WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = listOf(
                entry("morning", saturday, 9 * 60, 10 * 60),
                entry("evening", saturday, 20 * 60, 21 * 60)
            ),
            todoEntries = emptyList(),
            bufferMinutes = 30,
            zone = zone
        )
        assertEquals(7, timeline.days.size)
        val day = timeline.days.first { it.date.localDate == saturday }
        assertEquals(2, day.entries.size)
        assertEquals(9 * 60, day.entries[0].startMinute)
        assertEquals(10 * 60, day.entries[0].endMinute)
        assertEquals(20 * 60, day.entries[1].startMinute)
    }

    @Test
    fun overlappingEntriesGetSeparateLanesAndConflictFlags() {
        val timeline = WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = listOf(
                entry("a", saturday, 10 * 60, 11 * 60),
                entry("b", saturday, 10 * 60 + 30, 11 * 60 + 30)
            ),
            todoEntries = emptyList(),
            bufferMinutes = 0,
            zone = zone
        )
        val entries = timeline.days.first { it.date.localDate == saturday }.entries
        assertEquals(2, entries[0].laneCount)
        assertTrue(entries.map { it.lane }.containsAll(listOf(0, 1)))
        assertTrue(entries.all { it.hardConflict })
    }

    @Test
    fun crossDayCardRunsToAxisEndAndIsMarked() {
        val timeline = WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = listOf(entry("night", saturday, 23 * 60, 60)),
            todoEntries = emptyList(),
            bufferMinutes = 0,
            zone = zone
        )
        val layout = timeline.days.first { it.date.localDate == saturday }.entries.single()
        assertEquals(1_440, layout.endMinute)
        assertTrue(layout.continuesNextDay)
    }

    @Test
    fun adjacentColorsAlternate() {
        val timeline = WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = listOf(
                entry("a", saturday, 9 * 60, 10 * 60),
                entry("b", saturday, 10 * 60, 11 * 60),
                entry("c", saturday, 11 * 60, 12 * 60)
            ),
            todoEntries = emptyList(),
            bufferMinutes = 0,
            zone = zone
        )
        assertEquals(
            listOf(5, 0, 1),
            timeline.days.first { it.date.localDate == saturday }.entries.map { it.colorIndex }
        )
    }

    @Test
    fun adjacentDaysSamePartGetDifferentColors() {
        val monday = LocalDate.of(2026, 11, 16)
        val tuesday = LocalDate.of(2026, 11, 17)
        val timeline = WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = listOf(
                entry("monday", monday, 9 * 60, 10 * 60),
                entry("tuesday", tuesday, 9 * 60, 10 * 60)
            ),
            todoEntries = emptyList(),
            bufferMinutes = 0,
            zone = zone
        )
        val mondayColor = timeline.days.first { it.date.localDate == monday }.entries.single().colorIndex
        val tuesdayColor = timeline.days.first { it.date.localDate == tuesday }.entries.single().colorIndex
        assertTrue(mondayColor != tuesdayColor)
    }

    @Test
    fun entriesAreAssignedToDayPartsByStartTimeAndOrderedPerPart() {
        val timeline = WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = listOf(
                entry("morning", saturday, 9 * 60, 10 * 60),
                entry("noon", saturday, 12 * 60, 13 * 60),
                entry("lateAfternoon", saturday, 17 * 60 + 59, 18 * 60 + 20),
                entry("evening", saturday, 18 * 60, 19 * 60),
                entry("night", saturday, 23 * 60, 23 * 60 + 30)
            ),
            todoEntries = emptyList(),
            bufferMinutes = 0,
            zone = zone
        )
        val entries = timeline.days.first { it.date.localDate == saturday }.entries
        assertEquals(
            listOf(
                WeekDayPart.MORNING,
                WeekDayPart.AFTERNOON,
                WeekDayPart.AFTERNOON,
                WeekDayPart.EVENING,
                WeekDayPart.EVENING
            ),
            entries.map { it.dayPart }
        )
        assertEquals(listOf(1, 2, 2, 2, 2), entries.map { it.partEntryCount })
        assertEquals(listOf(0, 0, 1, 0, 1), entries.map { it.orderInPart })
    }

    @Test
    fun singleEntryFillsItsDayPart() {
        val timeline = WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = listOf(entry("evening", saturday, 20 * 60, 21 * 60)),
            todoEntries = emptyList(),
            bufferMinutes = 0,
            zone = zone
        )
        val layout = timeline.days.first { it.date.localDate == saturday }.entries.single()
        assertEquals(WeekDayPart.EVENING, layout.dayPart)
        assertEquals(0, layout.orderInPart)
        assertEquals(1, layout.partEntryCount)
    }

    @Test
    fun onlySchedulesWithStartAndEndAppearInTimeline() {
        val timeline = WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = listOf(
                entry("startOnly", saturday, 9 * 60, null),
                entry("todoTimed", saturday, 9 * 60, 10 * 60, category = EntryCategory.TODO),
                entry("full", saturday, 10 * 60, 11 * 60)
            ),
            todoEntries = emptyList(),
            bufferMinutes = 0,
            zone = zone
        )
        val ids = timeline.days.first { it.date.localDate == saturday }.entries.map { it.entry.id }
        assertEquals(listOf("full"), ids)
        assertFalse(ids.contains("startOnly"))
    }

    @Test
    fun untimedTodoGroupsSortByDateAndUndatedLast() {
        val timeline = WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = emptyList(),
            todoEntries = listOf(
                entry("todo22", saturday.plusDays(1), null, null, category = EntryCategory.TODO),
                entry("planNull", null, null, null, category = EntryCategory.PLAN),
                entry("wish22", saturday.plusDays(1), null, null, category = EntryCategory.WISH)
            ),
            bufferMinutes = 0,
            zone = zone
        )
        assertEquals(2, timeline.todoGroups.size)
        assertEquals(saturday.plusDays(1), timeline.todoGroups[0].date?.localDate)
        assertEquals(2, timeline.todoGroups[0].entries.size)
        assertTrue(timeline.todoGroups[1].date == null)
    }
}