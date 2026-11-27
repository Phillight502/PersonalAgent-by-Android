package org.example.personalagent.domain.review

import org.example.personalagent.domain.free.FreeSlot
import org.example.personalagent.domain.free.FreeSlotEngine
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import java.time.ZoneId

enum class ReviewProblemType {
    OVER_DENSE,
    LUNCH_OCCUPIED,
    CROSS_LOCATION,
    BOUNDARY,
    HARD_CONFLICT,
    SOFT_WARNING
}

data class ReviewProblem(
    val type: ReviewProblemType,
    val message: String,
    val entries: List<Entry>,
    val suggestionSlot: FreeSlot? = null
)

data class ReviewResult(
    val date: EntryDate,
    val problems: List<ReviewProblem>
) {
    val isReasonable: Boolean
        get() = problems.isEmpty()

    val summary: String
        get() = if (isReasonable) "安排合理" else problems.joinToString("；") { it.message }
}

object ReviewEngine {
    fun review(
        date: EntryDate,
        entries: List<Entry>,
        bufferMinutes: Int,
        now: AbsoluteInstant,
        zone: ZoneId
    ): ReviewResult {
        val timed = entries
            .filter {
                it.category == EntryCategory.SCHEDULE &&
                    it.status == EntryStatus.ACTIVE &&
                    !it.allDay &&
                    it.date == date &&
                    it.startTime != null
            }
            .sortedBy { it.startTime?.value ?: Int.MAX_VALUE }

        val problems = mutableListOf<ReviewProblem>()
        val intervals = timed.map { it to intervalMinutes(it) }

        if (timed.size >= OVER_DENSE_COUNT) {
            problems += ReviewProblem(
                type = ReviewProblemType.OVER_DENSE,
                message = "当天安排了 ${timed.size} 条日程，比较密集",
                entries = timed
            )
        } else {
            val totalMinutes = intervals.sumOf { (_, range) -> range.last - range.first + 1 }
            if (totalMinutes > OVER_DENSE_MINUTES) {
                problems += ReviewProblem(
                    type = ReviewProblemType.OVER_DENSE,
                    message = "当天日程总时长超过 6 小时，比较密集",
                    entries = timed
                )
            }
        }

        val lunch = intervals.firstOrNull { (_, range) ->
            range.first < LUNCH_END && LUNCH_START < range.last + 1
        }
        if (lunch != null) {
            problems += ReviewProblem(
                type = ReviewProblemType.LUNCH_OCCUPIED,
                message = "午休时段（12:00–13:00）被「${lunch.first.title}」占用",
                entries = listOf(lunch.first)
            )
        }

        for (index in 1 until timed.size) {
            val previous = timed[index - 1]
            val current = timed[index]
            val previousRange = intervals[index - 1].second
            val currentRange = intervals[index].second
            val gap = currentRange.first - previousRange.last - 1
            if (gap in 0 until CROSS_LOCATION_GAP_MINUTES &&
                previous.location != null &&
                current.location != null &&
                previous.location.isNotBlank() &&
                current.location.isNotBlank() &&
                previous.location != current.location
            ) {
                problems += ReviewProblem(
                    type = ReviewProblemType.CROSS_LOCATION,
                    message = "「${previous.title}」与「${current.title}」地点不同，间隔仅 $gap 分钟",
                    entries = listOf(previous, current)
                )
            }
        }

        intervals.forEach { (entry, range) ->
            if (range.first < WORK_START || range.last + 1 > WORK_END) {
                problems += ReviewProblem(
                    type = ReviewProblemType.BOUNDARY,
                    message = "「${entry.title}」超出 09:00–18:00 常规时段",
                    entries = listOf(entry)
                )
            }
        }

        for (first in timed.indices) {
            for (second in first + 1 until timed.size) {
                val (a, rangeA) = intervals[first]
                val (b, rangeB) = intervals[second]
                if (rangeA.first < rangeB.last + 1 && rangeB.first < rangeA.last + 1) {
                    val suggestion = suggestionFor(a, timed, date, bufferMinutes, now, zone)
                    problems += ReviewProblem(
                        type = ReviewProblemType.HARD_CONFLICT,
                        message = "「${a.title}」与「${b.title}」时间重叠",
                        entries = listOf(a, b),
                        suggestionSlot = suggestion
                    )
                } else {
                    val gap = when {
                        rangeA.last < rangeB.first -> rangeB.first - rangeA.last - 1
                        rangeB.last < rangeA.first -> rangeA.first - rangeB.last - 1
                        else -> 0
                    }
                    if (bufferMinutes > 0 && gap < bufferMinutes) {
                        problems += ReviewProblem(
                            type = ReviewProblemType.SOFT_WARNING,
                            message = "「${a.title}」与「${b.title}」仅间隔 $gap 分钟",
                            entries = listOf(a, b)
                        )
                    }
                }
            }
        }

        return ReviewResult(date, problems)
    }

    private fun suggestionFor(
        entry: Entry,
        entries: List<Entry>,
        date: EntryDate,
        bufferMinutes: Int,
        now: AbsoluteInstant,
        zone: ZoneId
    ): FreeSlot? {
        val duration = intervalMinutes(entry).let { it.last - it.first + 1 }
        val others = entries.filter { it.id != entry.id }
        return FreeSlotEngine.find(
            date = date,
            entries = others,
            now = now,
            zone = zone,
            expectedMinutes = duration,
            bufferMinutes = bufferMinutes
        ).firstOrNull()
    }

    private fun intervalMinutes(entry: Entry): IntRange {
        val start = entry.startTime?.value ?: 0
        val rawEnd = entry.endTime?.value
        val correctedEnd = when {
            rawEnd == null -> start + DEFAULT_SCHEDULE_MINUTES
            rawEnd <= start -> rawEnd + DAY_MINUTES
            else -> rawEnd
        }
        return start..(correctedEnd - 1)
    }

    private const val OVER_DENSE_COUNT = 4
    private const val OVER_DENSE_MINUTES = 360
    private const val LUNCH_START = 12 * 60
    private const val LUNCH_END = 13 * 60
    private const val CROSS_LOCATION_GAP_MINUTES = 30
    private const val WORK_START = 9 * 60
    private const val WORK_END = 18 * 60
    private const val DAY_MINUTES = 1_440
    private const val DEFAULT_SCHEDULE_MINUTES = 60
}