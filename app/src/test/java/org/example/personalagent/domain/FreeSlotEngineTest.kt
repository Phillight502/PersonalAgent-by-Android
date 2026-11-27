package org.example.personalagent.domain

import org.example.personalagent.domain.free.FreeSlotEngine
import org.example.personalagent.domain.free.FreeSlotPreferences
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class FreeSlotEngineTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val date = LocalDate.of(2026, 11, 23)
    private val now = AbsoluteInstant.of(LocalDateTime.of(2026, 11, 22, 20, 0), zone)

    private fun entry(
        id: String,
        start: Int?,
        end: Int?,
        allDay: Boolean = false,
        status: EntryStatus = EntryStatus.ACTIVE,
        day: LocalDate = date,
        category: EntryCategory = EntryCategory.SCHEDULE
    ) = Entry(
        id = id,
        category = category,
        title = id,
        date = EntryDate.of(day),
        startTime = start?.let { MinuteOfDay(it) },
        endTime = end?.let { MinuteOfDay(it) },
        allDay = allDay,
        status = status,
        createdAt = AbsoluteInstant(0),
        updatedAt = AbsoluteInstant(0),
        completedAt = if (status == EntryStatus.COMPLETED) AbsoluteInstant(0) else null
    )

    @Test
    fun bufferPushesFirstFreeSlotToElevenThirty() {
        val slots = FreeSlotEngine.find(
            date = EntryDate.of(date),
            entries = listOf(entry("meeting", 10 * 60, 11 * 60)),
            now = now,
            zone = zone
        )
        assertEquals(1, slots.size)
        assertEquals(MinuteOfDay.of(11, 30), slots.first().start)
        assertEquals(MinuteOfDay.of(18, 0), slots.first().end)
    }

    @Test
    fun zeroBufferKeepsNineToTenSlot() {
        val slots = FreeSlotEngine.find(
            date = EntryDate.of(date),
            entries = listOf(entry("meeting", 10 * 60, 11 * 60)),
            now = now,
            zone = zone,
            bufferMinutes = 0
        )
        assertEquals(MinuteOfDay.of(9, 0), slots.first().start)
        assertEquals(MinuteOfDay.of(10, 0), slots.first().end)
    }

    @Test
    fun allDayAndArchivedDoNotOccupy() {
        val slots = FreeSlotEngine.find(
            date = EntryDate.of(date),
            entries = listOf(
                entry("all", null, null, allDay = true),
                entry("done", 10 * 60, 11 * 60, status = EntryStatus.COMPLETED),
                entry("todo", 10 * 60, 11 * 60, category = EntryCategory.TODO)
            ),
            now = now,
            zone = zone,
            bufferMinutes = 0
        )
        assertEquals(MinuteOfDay.of(9, 0), slots.first().start)
        assertEquals(MinuteOfDay.of(18, 0), slots.first().end)
    }

    @Test
    fun todayClipsPastTime() {
        val today = LocalDate.of(2026, 11, 23)
        val midday = AbsoluteInstant.of(LocalDateTime.of(today, java.time.LocalTime.of(15, 0)), zone)
        val slots = FreeSlotEngine.find(
            date = EntryDate.of(today),
            entries = emptyList(),
            now = midday,
            zone = zone,
            bufferMinutes = 0
        )
        assertEquals(MinuteOfDay.of(15, 0), slots.first().start)
        assertEquals(MinuteOfDay.of(18, 0), slots.first().end)
    }

    @Test
    fun returnsAtMostFiveSlots() {
        val gaps = (9..17).map { hour ->
            entry("e$hour", hour * 60, hour * 60 + 10)
        }
        val slots = FreeSlotEngine.find(
            date = EntryDate.of(date),
            entries = gaps,
            now = now,
            zone = zone,
            expectedMinutes = 5,
            bufferMinutes = 0
        )
        assertEquals(5, slots.size)
        assertTrue(slots.zipWithNext().all { (a, b) -> a.start < b.start })
    }

    @Test
    fun preferencesCanOnlyTightenWindow() {
        val slots = FreeSlotEngine.find(
            date = EntryDate.of(date),
            entries = emptyList(),
            now = now,
            zone = zone,
            bufferMinutes = 0,
            preferences = FreeSlotPreferences(
                earliest = MinuteOfDay.of(10, 0),
                latest = MinuteOfDay.of(12, 0)
            )
        )
        assertEquals(1, slots.size)
        assertEquals(MinuteOfDay.of(10, 0), slots.first().start)
        assertEquals(MinuteOfDay.of(12, 0), slots.first().end)
    }

    @Test
    fun previousDayCrossMidnightEntryOccupiesEarlyMorning() {
        val slots = FreeSlotEngine.find(
            date = EntryDate.of(date),
            entries = listOf(entry("night", 23 * 60, 60, day = date.minusDays(1))),
            now = now,
            zone = zone,
            windowStart = MinuteOfDay.of(0, 0),
            windowEnd = MinuteOfDay.of(6, 0),
            expectedMinutes = 60,
            bufferMinutes = 0
        )
        assertEquals(1, slots.size)
        assertEquals(MinuteOfDay.of(1, 0), slots.first().start)
        assertEquals(MinuteOfDay.of(6, 0), slots.first().end)
    }
}