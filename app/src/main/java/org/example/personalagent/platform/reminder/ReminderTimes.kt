package org.example.personalagent.platform.reminder

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.RepeatRule
import org.example.personalagent.domain.model.time.EntryDate
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

object ReminderTimes {
    private const val MAX_OCCURRENCES = 3650
    private const val MILLIS_PER_MINUTE = 60_000L

    fun isReminderItem(entry: Entry): Boolean =
        entry.status == EntryStatus.ACTIVE &&
            entry.reminderEnabled &&
            !entry.allDay &&
            entry.date != null &&
            entry.startTime != null

    fun isEligible(entry: Entry, fromMillis: Long, zone: ZoneId): Boolean =
        nextTriggerAt(entry, fromMillis, zone) != null

    fun nextTriggerAt(entry: Entry, fromMillis: Long, zone: ZoneId): Long? {
        if (!isReminderItem(entry)) return null
        val date = entry.date ?: return null
        val startTime = entry.startTime ?: return null
        val beforeMillis = (entry.remindBefore?.minutes ?: 0) * MILLIS_PER_MINUTE
        if (entry.repeatRule == RepeatRule.NONE) {
            val triggerAt = date.startInstant(startTime, zone).toEpochMilli() - beforeMillis
            return triggerAt.takeIf { it > fromMillis }
        }
        for (index in 0..MAX_OCCURRENCES) {
            val occurrence = occurrenceDate(date, entry.repeatRule, index) ?: continue
            val triggerAt = occurrence.startInstant(startTime, zone).toEpochMilli() - beforeMillis
            if (triggerAt > fromMillis) return triggerAt
        }
        return null
    }

    private fun occurrenceDate(anchor: EntryDate, rule: RepeatRule, index: Int): EntryDate? {
        val base = anchor.localDate
        val date = when (rule) {
            RepeatRule.DAILY -> base.plusDays(index.toLong())
            RepeatRule.WEEKLY -> base.plusWeeks(index.toLong())
            RepeatRule.MONTHLY -> monthlyDate(base, index)
            RepeatRule.YEARLY -> runCatching {
                LocalDate.of(base.year + index, base.monthValue, base.dayOfMonth)
            }.getOrNull()
            RepeatRule.NONE -> base
        }
        return date?.let { EntryDate.of(it) }
    }

    private fun monthlyDate(base: LocalDate, index: Int): LocalDate? {
        val month = YearMonth.from(base).plusMonths(index.toLong())
        if (base.dayOfMonth > month.lengthOfMonth()) return null
        return month.atDay(base.dayOfMonth)
    }
}