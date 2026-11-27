package org.example.personalagent.domain

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.RepeatRule
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.recurrence.RecurrenceExpander
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecurrenceExpanderTest {
    private fun entry(
        date: LocalDate,
        rule: RepeatRule,
        status: EntryStatus = EntryStatus.ACTIVE
    ) = Entry(
        id = "e1",
        category = EntryCategory.SCHEDULE,
        title = "重复",
        date = EntryDate.of(date),
        startTime = MinuteOfDay.of(9, 0),
        endTime = MinuteOfDay.of(10, 0),
        repeatRule = rule,
        status = status,
        createdAt = AbsoluteInstant(0),
        updatedAt = AbsoluteInstant(0),
        completedAt = if (status == EntryStatus.COMPLETED) AbsoluteInstant(0) else null
    )

    private fun days(result: List<Entry>) = result.map { it.date!!.localDate }

    @Test
    fun dailyExpandsAcrossMonthAndDoesNotCopyRows() {
        val anchor = LocalDate.of(2026, 11, 21)
        val result = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.DAILY),
            EntryDate.of(LocalDate.of(2026, 11, 22)),
            EntryDate.of(LocalDate.of(2026, 12, 1))
        )
        assertEquals(10, result.size)
        assertEquals(LocalDate.of(2026, 11, 22), result.first().date!!.localDate)
        assertEquals(LocalDate.of(2026, 12, 1), result.last().date!!.localDate)
        assertTrue(result.all { it.id == "e1" })
    }

    @Test
    fun weeklySkipsDaysBeforeAnchorAndKeepsWeekday() {
        val anchor = LocalDate.of(2026, 11, 20)
        val result = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.WEEKLY),
            EntryDate.of(LocalDate.of(2026, 11, 21)),
            EntryDate.of(LocalDate.of(2026, 12, 4))
        )
        assertEquals(
            listOf(LocalDate.of(2026, 11, 27), LocalDate.of(2026, 12, 4)),
            days(result)
        )
    }

    @Test
    fun monthlySkipsMissingDayAndResumes() {
        val anchor = LocalDate.of(2026, 1, 31)
        val february = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.MONTHLY),
            EntryDate.of(LocalDate.of(2026, 2, 1)),
            EntryDate.of(LocalDate.of(2026, 2, 28))
        )
        assertTrue(february.isEmpty())
        val march = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.MONTHLY),
            EntryDate.of(LocalDate.of(2026, 3, 1)),
            EntryDate.of(LocalDate.of(2026, 3, 31))
        )
        assertEquals(listOf(LocalDate.of(2026, 3, 31)), days(march))
    }

    @Test
    fun yearlySkipsLeapDayInCommonYear() {
        val anchor = LocalDate.of(2024, 2, 29)
        val common = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.YEARLY),
            EntryDate.of(LocalDate.of(2025, 1, 1)),
            EntryDate.of(LocalDate.of(2025, 12, 31))
        )
        assertTrue(common.isEmpty())
        val leap = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.YEARLY),
            EntryDate.of(LocalDate.of(2028, 1, 1)),
            EntryDate.of(LocalDate.of(2028, 12, 31))
        )
        assertEquals(listOf(LocalDate.of(2028, 2, 29)), days(leap))
    }

    @Test
    fun completedSeriesIsTerminated() {
        val anchor = LocalDate.of(2026, 11, 20)
        val result = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.WEEKLY, EntryStatus.COMPLETED),
            EntryDate.of(LocalDate.of(2026, 11, 21)),
            EntryDate.of(LocalDate.of(2026, 12, 4))
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun nonRepeatingOnlyShowsAnchorDate() {
        val anchor = LocalDate.of(2026, 11, 21)
        val result = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.NONE),
            EntryDate.of(LocalDate.of(2026, 11, 22)),
            EntryDate.of(LocalDate.of(2026, 11, 30))
        )
        assertTrue(result.isEmpty())
        val onAnchor = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.NONE),
            EntryDate.of(anchor),
            EntryDate.of(anchor)
        )
        assertEquals(1, onAnchor.size)
    }

    @Test
    fun anchorItselfIsFirstInstance() {
        val anchor = LocalDate.of(2026, 11, 21)
        val result = RecurrenceExpander.expand(
            entry(anchor, RepeatRule.DAILY),
            EntryDate.of(anchor.minusDays(1)),
            EntryDate.of(anchor)
        )
        assertEquals(listOf(anchor), days(result))
    }
}