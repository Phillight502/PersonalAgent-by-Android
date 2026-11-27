package org.example.personalagent.platform.reminder

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.RepeatRule
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.model.time.RemindBefore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReminderTimesTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun entry(
        date: LocalDate,
        startMinute: Int,
        repeatRule: RepeatRule = RepeatRule.NONE,
        remindBefore: Int? = null,
        reminderEnabled: Boolean = true,
        allDay: Boolean = false,
        status: EntryStatus = EntryStatus.ACTIVE
    ) = Entry(
        id = "entry",
        category = EntryCategory.SCHEDULE,
        title = "周会",
        date = EntryDate.of(date),
        startTime = MinuteOfDay(startMinute),
        allDay = allDay,
        repeatRule = repeatRule,
        reminderEnabled = reminderEnabled,
        remindBefore = remindBefore?.let { RemindBefore(it) },
        status = status,
        createdAt = AbsoluteInstant(0),
        updatedAt = AbsoluteInstant(0),
        completedAt = if (status == EntryStatus.COMPLETED) AbsoluteInstant(0) else null
    )

    private fun millis(date: LocalDate, hour: Int, minute: Int): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun singleEntryTriggersOnTime() {
        val date = LocalDate.of(2026, 11, 21)
        val trigger = ReminderTimes.nextTriggerAt(entry(date, 15 * 60), millis(date, 14, 0), zone)
        assertEquals(millis(date, 15, 0), trigger)
    }

    @Test
    fun singleEntryUsesRemindBefore() {
        val date = LocalDate.of(2026, 11, 21)
        val trigger = ReminderTimes.nextTriggerAt(
            entry(date, 15 * 60, remindBefore = 30),
            millis(date, 14, 0),
            zone
        )
        assertEquals(millis(date, 14, 30), trigger)
    }

    @Test
    fun singleEntrySkipsWhenPast() {
        val date = LocalDate.of(2026, 11, 21)
        assertNull(
            ReminderTimes.nextTriggerAt(entry(date, 15 * 60), millis(date, 15, 0), zone)
        )
    }

    @Test
    fun dailyEntryMovesToNextDay() {
        val anchor = LocalDate.of(2026, 11, 21)
        val trigger = ReminderTimes.nextTriggerAt(
            entry(anchor, 9 * 60, RepeatRule.DAILY),
            millis(anchor, 10, 0),
            zone
        )
        assertEquals(millis(anchor.plusDays(1), 9, 0), trigger)
    }

    @Test
    fun weeklyEntryMovesToNextWeek() {
        val anchor = LocalDate.of(2026, 11, 21)
        val trigger = ReminderTimes.nextTriggerAt(
            entry(anchor, 9 * 60, RepeatRule.WEEKLY),
            millis(anchor, 10, 0),
            zone
        )
        assertEquals(millis(anchor.plusWeeks(1), 9, 0), trigger)
    }

    @Test
    fun monthlyEntrySkipsMissingDay() {
        val anchor = LocalDate.of(2026, 1, 31)
        val trigger = ReminderTimes.nextTriggerAt(
            entry(anchor, 10 * 60, RepeatRule.MONTHLY),
            millis(LocalDate.of(2026, 2, 1), 0, 0),
            zone
        )
        assertEquals(millis(LocalDate.of(2026, 3, 31), 10, 0), trigger)
    }

    @Test
    fun yearlyEntrySkipsLeapDayInCommonYear() {
        val anchor = LocalDate.of(2024, 2, 29)
        val trigger = ReminderTimes.nextTriggerAt(
            entry(anchor, 9 * 60, RepeatRule.YEARLY),
            millis(LocalDate.of(2025, 1, 1), 0, 0),
            zone
        )
        assertEquals(millis(LocalDate.of(2028, 2, 29), 9, 0), trigger)
    }

    @Test
    fun remindBeforeCrossesDayBoundary() {
        val date = LocalDate.of(2026, 11, 22)
        val trigger = ReminderTimes.nextTriggerAt(
            entry(date, 30, remindBefore = 60),
            millis(LocalDate.of(2026, 11, 21), 23, 0),
            zone
        )
        assertEquals(millis(LocalDate.of(2026, 11, 21), 23, 30), trigger)
    }

    @Test
    fun ineligibleEntriesHaveNoTrigger() {
        val date = LocalDate.of(2026, 11, 21)
        val from = millis(date, 8, 0)
        assertNull(ReminderTimes.nextTriggerAt(entry(date, 9 * 60, allDay = true), from, zone))
        assertNull(
            ReminderTimes.nextTriggerAt(entry(date, 9 * 60, reminderEnabled = false), from, zone)
        )
        assertNull(
            ReminderTimes.nextTriggerAt(
                entry(date, 9 * 60, status = EntryStatus.CANCELLED),
                from,
                zone
            )
        )
        assertFalse(
            ReminderTimes.isEligible(entry(date, 9 * 60, status = EntryStatus.COMPLETED), from, zone)
        )
        assertFalse(ReminderTimes.isReminderItem(entry(date, 9 * 60, allDay = true)))
        assertTrue(ReminderTimes.isReminderItem(entry(date, 9 * 60)))
    }
}