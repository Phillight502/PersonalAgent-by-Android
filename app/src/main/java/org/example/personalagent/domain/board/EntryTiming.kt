package org.example.personalagent.domain.board

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import java.time.LocalDate
import java.time.ZoneId

object EntryTiming {
    fun isPast(
        entry: Entry,
        date: EntryDate,
        today: LocalDate,
        now: AbsoluteInstant,
        zone: ZoneId
    ): Boolean {
        if (entry.allDay || entry.startTime == null) return false
        if (entry.category == EntryCategory.PLAN || entry.category == EntryCategory.WISH) return false
        if (date.localDate.isBefore(today)) return true
        if (date.localDate.isAfter(today)) return false

        val nowInstant = now.toInstant()
        return when (entry.category) {
            EntryCategory.SCHEDULE -> {
                val end = entry.endInstant(zone)
                    ?: entry.startInstant(zone)?.plusSeconds(DEFAULT_SCHEDULE_SECONDS)
                end != null && !nowInstant.isBefore(end)
            }
            EntryCategory.TODO -> {
                val deadline = entry.startInstant(zone) ?: return false
                !nowInstant.isBefore(deadline)
            }
            else -> false
        }
    }

    private const val DEFAULT_SCHEDULE_SECONDS = 3_600L
}