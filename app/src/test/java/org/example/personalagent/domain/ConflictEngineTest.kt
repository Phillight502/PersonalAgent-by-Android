package org.example.personalagent.domain

import org.example.personalagent.domain.conflict.ConflictEngine
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ConflictEngineTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val date = LocalDate.of(2026, 11, 21)

    private fun entry(
        id: String,
        start: Int?,
        end: Int?,
        allDay: Boolean = false,
        category: EntryCategory = EntryCategory.SCHEDULE,
        status: EntryStatus = EntryStatus.ACTIVE,
        day: LocalDate = date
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
    fun touchingIntervalsAreNotHardConflictButSoftWhenBuffered() {
        val existing = entry("a", 9 * 60, 10 * 60)
        val candidate = entry("b", 10 * 60, 11 * 60)
        val report = ConflictEngine.evaluate(candidate, listOf(existing), 30, zone)
        assertTrue(report.hardConflicts.isEmpty())
        assertEquals(1, report.softConflicts.size)
        assertEquals(0L, report.softConflicts.first().gapMinutes)
    }

    @Test
    fun bufferZeroDoesNotWarnTouchingIntervals() {
        val existing = entry("a", 9 * 60, 10 * 60)
        val candidate = entry("b", 10 * 60, 11 * 60)
        val report = ConflictEngine.evaluate(candidate, listOf(existing), 0, zone)
        assertTrue(report.hardConflicts.isEmpty())
        assertTrue(report.softConflicts.isEmpty())
    }

    @Test
    fun missingEndUsesDefaultHourForConflict() {
        val existing = entry("a", 10 * 60, null)
        val candidate = entry("b", 10 * 60 + 30, 11 * 60 + 30)
        val report = ConflictEngine.evaluate(candidate, listOf(existing), 30, zone)
        assertEquals(1, report.hardConflicts.size)
    }

    @Test
    fun crossDayIntervalOverlapsNextDayCandidate() {
        val existing = entry("a", 23 * 60, 60)
        val candidate = entry("b", 30, 90, day = date.plusDays(1))
        val report = ConflictEngine.evaluate(candidate, listOf(existing), 30, zone)
        assertEquals(1, report.hardConflicts.size)
        assertTrue(report.hardConflicts.first().message.contains("00:30"))
    }

    @Test
    fun allDayEntryOnlyProducesHint() {
        val allDay = entry("all", null, null, allDay = true)
        val candidate = entry("b", 10 * 60, 11 * 60)
        val report = ConflictEngine.evaluate(candidate, listOf(allDay), 30, zone)
        assertTrue(report.hardConflicts.isEmpty())
        assertTrue(report.softConflicts.isEmpty())
        assertEquals(listOf("all"), report.allDayEntries.map { it.id })
    }

    @Test
    fun editingSelfExcludesSelf() {
        val candidate = entry("a", 10 * 60, 11 * 60)
        val report = ConflictEngine.evaluate(candidate, listOf(candidate), 30, zone)
        assertFalse(report.hasIssues)
    }

    @Test
    fun todosDoNotParticipate() {
        val todo = entry("todo", 10 * 60, 11 * 60, category = EntryCategory.TODO)
        val candidate = entry("b", 10 * 60, 11 * 60)
        val report = ConflictEngine.evaluate(candidate, listOf(todo), 30, zone)
        assertFalse(report.hasIssues)
    }

    @Test
    fun archivedEntryDoesNotParticipate() {
        val archived = entry("old", 10 * 60, 11 * 60, status = EntryStatus.COMPLETED)
        val candidate = entry("b", 10 * 60, 11 * 60)
        val report = ConflictEngine.evaluate(candidate, listOf(archived), 30, zone)
        assertFalse(report.hasIssues)
    }
}