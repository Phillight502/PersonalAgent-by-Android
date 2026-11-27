package org.example.personalagent.domain.week

import org.example.personalagent.domain.conflict.ConflictEngine
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.EntryDate
import java.time.ZoneId

data class WeekTimeline(
    val weekStart: EntryDate,
    val days: List<WeekDayTimeline>,
    val todoGroups: List<WeekTodoGroup>
)

data class WeekDayTimeline(
    val date: EntryDate,
    val entries: List<WeekEntryLayout>
)

enum class WeekDayPart {
    MORNING,
    AFTERNOON,
    EVENING;

    companion object {
        val ordered: List<WeekDayPart> = listOf(MORNING, AFTERNOON, EVENING)

        fun of(startMinute: Int): WeekDayPart = when {
            startMinute < 12 * 60 -> MORNING
            startMinute < 18 * 60 -> AFTERNOON
            else -> EVENING
        }
    }
}

data class WeekEntryLayout(
    val entry: Entry,
    val startMinute: Int,
    val endMinute: Int,
    val lane: Int,
    val laneCount: Int,
    val colorIndex: Int,
    val dayPart: WeekDayPart,
    val orderInPart: Int,
    val partEntryCount: Int,
    val hardConflict: Boolean,
    val softWarning: Boolean,
    val continuesNextDay: Boolean
)

data class WeekTodoGroup(
    val date: EntryDate?,
    val entries: List<Entry>
)

object WeekTimelineBuilder {
    fun weekStart(date: EntryDate): EntryDate {
        val offset = date.localDate.dayOfWeek.value - 1
        return EntryDate.ofEpochDay(date.epochDay - offset)
    }

    fun build(
        weekStart: EntryDate,
        instances: List<Entry>,
        todoEntries: List<Entry>,
        bufferMinutes: Int,
        zone: ZoneId
    ): WeekTimeline {
        val weekEnd = EntryDate.ofEpochDay(weekStart.epochDay + 6)
        val days = (0L..6L).map { offset ->
            val date = EntryDate.ofEpochDay(weekStart.epochDay + offset)
            WeekDayTimeline(date, layoutsFor(date, instances, bufferMinutes, zone, offset.toInt()))
        }
        return WeekTimeline(
            weekStart = weekStart,
            days = days,
            todoGroups = todoGroups(todoEntries, weekStart, weekEnd)
        )
    }

    private fun layoutsFor(
        date: EntryDate,
        instances: List<Entry>,
        bufferMinutes: Int,
        zone: ZoneId,
        dayIndex: Int
    ): List<WeekEntryLayout> {
        val entries = instances
            .filter {
                it.category == EntryCategory.SCHEDULE &&
                    it.status == EntryStatus.ACTIVE &&
                    !it.allDay &&
                    it.date == date &&
                    it.startTime != null &&
                    it.endTime != null
            }
            .sortedWith(compareBy<Entry>({ it.startTime?.value ?: Int.MAX_VALUE }, { it.endTime?.value ?: 0 }))
        if (entries.isEmpty()) return emptyList()

        val laneEnds = mutableListOf<Int>()
        val laneOf = mutableMapOf<String, Int>()
        val ends = entries.map { entry ->
            val start = entry.startTime!!.value
            val end = if (entry.endTime!!.value <= start) DAY_MINUTES else entry.endTime!!.value
            var lane = laneEnds.indexOfFirst { it <= start }
            if (lane == -1) {
                lane = laneEnds.size
                laneEnds += end
            } else {
                laneEnds[lane] = end
            }
            laneOf[entry.id] = lane
            start to end
        }
        val laneCount = maxOf(1, laneEnds.size)

        val hardIds = mutableSetOf<String>()
        val softIds = mutableSetOf<String>()
        entries.forEach { entry ->
            val report = ConflictEngine.evaluate(entry, entries, bufferMinutes, zone)
            if (report.hardConflicts.isNotEmpty()) hardIds += entry.id
            if (report.softConflicts.isNotEmpty()) softIds += entry.id
        }

        val partCounts = entries.groupingBy { WeekDayPart.of(it.startTime!!.value) }.eachCount()
        val partCursor = mutableMapOf<WeekDayPart, Int>()

        return entries.mapIndexed { index, entry ->
            val (start, end) = ends[index]
            val part = WeekDayPart.of(start)
            val orderInPart = partCursor[part] ?: 0
            partCursor[part] = orderInPart + 1
            WeekEntryLayout(
                entry = entry,
                startMinute = start,
                endMinute = end,
                lane = laneOf[entry.id] ?: 0,
                laneCount = laneCount,
                colorIndex = (dayIndex + part.ordinal * 2 + orderInPart) % COLOR_COUNT,
                dayPart = part,
                orderInPart = orderInPart,
                partEntryCount = partCounts.getValue(part),
                hardConflict = entry.id in hardIds,
                softWarning = entry.id in softIds,
                continuesNextDay = end == DAY_MINUTES && entry.endTime!!.value <= entry.startTime!!.value
            )
        }
    }

    private fun todoGroups(
        entries: List<Entry>,
        weekStart: EntryDate,
        weekEnd: EntryDate
    ): List<WeekTodoGroup> {
        val candidates = entries.filter {
            it.status == EntryStatus.ACTIVE &&
                it.startTime == null &&
                !it.allDay &&
                (it.category == EntryCategory.TODO ||
                    it.category == EntryCategory.PLAN ||
                    it.category == EntryCategory.WISH)
        }
        val grouped = candidates
            .filter { entry ->
                val date = entry.date
                date == null || (date >= weekStart && date <= weekEnd)
            }
            .groupBy { it.date }
        return grouped.entries
            .sortedWith(compareBy<Map.Entry<EntryDate?, List<Entry>>>(
                { if (it.key == null) 1 else 0 },
                { it.key?.epochDay ?: Long.MAX_VALUE }
            ))
            .map { (date, items) ->
                WeekTodoGroup(
                    date = date,
                    entries = items.sortedByDescending { it.updatedAt.epochMillis }
                )
            }
            .filter { it.entries.isNotEmpty() }
    }

    private const val DAY_MINUTES = 1_440
    private const val COLOR_COUNT = 6
}