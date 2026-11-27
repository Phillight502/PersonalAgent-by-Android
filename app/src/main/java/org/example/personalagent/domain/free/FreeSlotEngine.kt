package org.example.personalagent.domain.free

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import java.time.ZoneId

data class FreeSlot(
    val start: MinuteOfDay,
    val end: MinuteOfDay,
    val durationMinutes: Int
)

data class FreeSlotPreferences(
    val earliest: MinuteOfDay? = null,
    val latest: MinuteOfDay? = null
)

object FreeSlotEngine {
    fun find(
        date: EntryDate,
        entries: List<Entry>,
        now: AbsoluteInstant,
        zone: ZoneId,
        windowStart: MinuteOfDay = MinuteOfDay.of(9, 0),
        windowEnd: MinuteOfDay = MinuteOfDay.of(18, 0),
        expectedMinutes: Int = 60,
        bufferMinutes: Int = 30,
        maxSlots: Int = 5,
        preferences: FreeSlotPreferences = FreeSlotPreferences()
    ): List<FreeSlot> {
        if (expectedMinutes <= 0 || maxSlots <= 0) return emptyList()

        var start = windowStart.value
        var end = windowEnd.value
        preferences.earliest?.let { start = maxOf(start, it.value) }
        preferences.latest?.let { end = minOf(end, it.value) }

        if (date == EntryDate.of(now.toLocalDateTime(zone).toLocalDate())) {
            val time = now.toLocalDateTime(zone).toLocalTime()
            val currentMinute = time.hour * 60 + time.minute +
                if (time.second > 0 || time.nano > 0) 1 else 0
            start = maxOf(start, currentMinute)
        }
        if (start >= end) return emptyList()

        val midnight = date.localDate.atStartOfDay(zone).toInstant()
        val buffer = bufferMinutes.coerceAtLeast(0)
        val occupied = entries
            .filter {
                it.category == EntryCategory.SCHEDULE &&
                    it.status == EntryStatus.ACTIVE &&
                    !it.allDay &&
                    it.startTime != null &&
                    it.date != null
            }
            .mapNotNull { entry ->
                val entryStart = entry.startInstant(zone) ?: return@mapNotNull null
                val entryEnd = entry.endInstant(zone)
                    ?: entryStart.plusSeconds(DEFAULT_SCHEDULE_SECONDS)
                val rawStart = minutesBetween(midnight, entryStart)
                val rawEnd = minutesBetween(midnight, entryEnd)
                val clippedStart = maxOf(0, rawStart - buffer)
                val clippedEnd = minOf(DAY_MINUTES, rawEnd + buffer)
                if (clippedEnd <= 0 || clippedStart >= DAY_MINUTES || clippedEnd <= clippedStart) {
                    null
                } else {
                    clippedStart to clippedEnd
                }
            }
            .sortedBy { it.first }

        val merged = mutableListOf<IntRange>()
        for ((occupiedStart, occupiedEnd) in occupied) {
            val last = merged.lastOrNull()
            if (last == null || occupiedStart > last.last) {
                merged += occupiedStart..(occupiedEnd - 1)
            } else if (occupiedEnd - 1 > last.last) {
                merged[merged.lastIndex] = last.first..(occupiedEnd - 1)
            }
        }

        val slots = mutableListOf<FreeSlot>()
        var cursor = start
        for (range in merged) {
            val occupiedStart = range.first
            val occupiedEnd = range.last + 1
            if (occupiedStart > cursor) {
                addSlot(slots, cursor, occupiedStart, expectedMinutes, maxSlots)
            }
            cursor = maxOf(cursor, occupiedEnd)
            if (slots.size >= maxSlots) break
        }
        if (slots.size < maxSlots && cursor < end) {
            addSlot(slots, cursor, end, expectedMinutes, maxSlots)
        }
        return slots
    }

    private fun addSlot(
        slots: MutableList<FreeSlot>,
        start: Int,
        end: Int,
        expectedMinutes: Int,
        maxSlots: Int
    ) {
        if (slots.size >= maxSlots || start >= end) return
        val duration = end - start
        if (duration < expectedMinutes) return
        slots += FreeSlot(
            start = MinuteOfDay(start),
            end = MinuteOfDay(end),
            durationMinutes = duration
        )
    }

    private fun minutesBetween(midnight: java.time.Instant, instant: java.time.Instant): Int =
        ((instant.toEpochMilli() - midnight.toEpochMilli()) / 60_000L).toInt()

    private const val DEFAULT_SCHEDULE_SECONDS = 3_600L
    private const val DAY_MINUTES = 1_440
}