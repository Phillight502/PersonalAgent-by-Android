package org.example.personalagent.domain.recurrence

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.RepeatRule
import org.example.personalagent.domain.model.time.EntryDate
import java.time.DateTimeException

object RecurrenceExpander {
    fun expand(entry: Entry, from: EntryDate, to: EntryDate): List<Entry> {
        if (entry.status != EntryStatus.ACTIVE) return emptyList()
        val anchor = entry.date ?: return emptyList()
        if (to < anchor) return emptyList()

        val start = if (from < anchor) anchor else from
        val dates = when (entry.repeatRule) {
            RepeatRule.NONE -> if (anchor >= from && anchor <= to) listOf(anchor) else emptyList()
            RepeatRule.DAILY -> daily(anchor, start, to)
            RepeatRule.WEEKLY -> weekly(anchor, start, to)
            RepeatRule.MONTHLY -> monthly(anchor, start, to)
            RepeatRule.YEARLY -> yearly(anchor, start, to)
        }
        return dates.map { entry.copy(date = it) }
    }

    private fun daily(anchor: EntryDate, from: EntryDate, to: EntryDate): List<EntryDate> {
        val result = mutableListOf<EntryDate>()
        var day = from.epochDay
        while (day <= to.epochDay && result.size < MAX_INSTANCES) {
            result += EntryDate.ofEpochDay(day)
            day += 1
        }
        return result
    }

    private fun weekly(anchor: EntryDate, from: EntryDate, to: EntryDate): List<EntryDate> {
        val targetDayOfWeek = anchor.localDate.dayOfWeek.value
        val result = mutableListOf<EntryDate>()
        var day = from.epochDay
        while (day <= to.epochDay && result.size < MAX_INSTANCES) {
            val date = EntryDate.ofEpochDay(day)
            if (date.localDate.dayOfWeek.value == targetDayOfWeek) {
                result += date
            }
            day += 1
        }
        return result
    }

    private fun monthly(anchor: EntryDate, from: EntryDate, to: EntryDate): List<EntryDate> {
        val result = mutableListOf<EntryDate>()
        val anchorDate = anchor.localDate
        var year = from.localDate.year
        var month = from.localDate.monthValue
        while ((year < to.localDate.year || (year == to.localDate.year && month <= to.localDate.monthValue)) &&
            result.size < MAX_INSTANCES
        ) {
            val date = try {
                EntryDate.of(year, month, anchorDate.dayOfMonth)
            } catch (e: IllegalArgumentException) {
                null
            }
            if (date != null && date >= from && date <= to) {
                result += date
            }
            if (month == 12) {
                month = 1
                year += 1
            } else {
                month += 1
            }
        }
        return result
    }

    private fun yearly(anchor: EntryDate, from: EntryDate, to: EntryDate): List<EntryDate> {
        val result = mutableListOf<EntryDate>()
        val anchorDate = anchor.localDate
        for (year in from.localDate.year..to.localDate.year) {
            val date = try {
                EntryDate.of(year, anchorDate.monthValue, anchorDate.dayOfMonth)
            } catch (e: IllegalArgumentException) {
                null
            }
            if (date != null && date >= from && date <= to) {
                result += date
            }
            if (result.size >= MAX_INSTANCES) break
        }
        return result
    }

    private const val MAX_INSTANCES = 3_660
}