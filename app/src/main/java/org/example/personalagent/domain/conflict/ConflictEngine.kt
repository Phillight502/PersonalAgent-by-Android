package org.example.personalagent.domain.conflict

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ConflictKind {
    HARD,
    SOFT
}

data class Conflict(
    val other: Entry,
    val kind: ConflictKind,
    val overlapStart: Instant?,
    val overlapEnd: Instant?,
    val gapMinutes: Long?,
    val message: String
)

data class ConflictReport(
    val hardConflicts: List<Conflict>,
    val softConflicts: List<Conflict>,
    val allDayEntries: List<Entry>
) {
    val hasIssues: Boolean
        get() = hardConflicts.isNotEmpty() || softConflicts.isNotEmpty() || allDayEntries.isNotEmpty()
}

object ConflictEngine {
    fun evaluate(
        candidate: Entry,
        existing: List<Entry>,
        bufferMinutes: Int,
        zone: ZoneId,
        excludeId: String? = candidate.id
    ): ConflictReport {
        val candidateInterval = interval(candidate, zone)
        val allDayEntries = existing
            .filter {
                it.id != excludeId &&
                    it.status == EntryStatus.ACTIVE &&
                    it.allDay &&
                    it.date == candidate.date
            }
            .distinctBy { it.id }
        if (candidateInterval == null) {
            return ConflictReport(emptyList(), emptyList(), allDayEntries)
        }

        val hard = mutableListOf<Conflict>()
        val soft = mutableListOf<Conflict>()
        val bufferMillis = bufferMinutes.coerceAtLeast(0) * 60_000L

        existing
            .filter { it.id != excludeId }
            .distinctBy { it.id }
            .forEach { other ->
                val otherInterval = interval(other, zone) ?: return@forEach
                val (candidateStart, candidateEnd) = candidateInterval
                val (otherStart, otherEnd) = otherInterval

                if (candidateStart < otherEnd && otherStart < candidateEnd) {
                    val overlapStart = maxOf(candidateStart, otherStart)
                    val overlapEnd = minOf(candidateEnd, otherEnd)
                    hard += Conflict(
                        other = other,
                        kind = ConflictKind.HARD,
                        overlapStart = overlapStart,
                        overlapEnd = overlapEnd,
                        gapMinutes = null,
                        message = "与「${other.title}」时间重叠（${rangeText(overlapStart, overlapEnd, zone)}）"
                    )
                } else if (bufferMillis > 0) {
                    val gap = when {
                        candidateEnd <= otherStart -> otherStart.toEpochMilli() - candidateEnd.toEpochMilli()
                        otherEnd <= candidateStart -> candidateStart.toEpochMilli() - otherEnd.toEpochMilli()
                        else -> null
                    }
                    if (gap != null && gap >= 0 && gap < bufferMillis) {
                        val minutes = gap / 60_000L
                        soft += Conflict(
                            other = other,
                            kind = ConflictKind.SOFT,
                            overlapStart = null,
                            overlapEnd = null,
                            gapMinutes = minutes,
                            message = "与「${other.title}」仅间隔 ${minutes} 分钟，排得比较紧"
                        )
                    }
                }
            }

        return ConflictReport(
            hardConflicts = hard.sortedBy { it.other.startTime?.value ?: Int.MAX_VALUE },
            softConflicts = soft.sortedBy { it.other.startTime?.value ?: Int.MAX_VALUE },
            allDayEntries = allDayEntries
        )
    }

    private fun interval(entry: Entry, zone: ZoneId): Pair<Instant, Instant>? {
        if (entry.category != EntryCategory.SCHEDULE) return null
        if (entry.allDay || entry.date == null || entry.startTime == null) return null
        if (entry.status != EntryStatus.ACTIVE) return null
        val start = entry.startInstant(zone) ?: return null
        val end = entry.endInstant(zone) ?: start.plusSeconds(DEFAULT_SCHEDULE_SECONDS)
        return start to end
    }

    private fun rangeText(start: Instant, end: Instant, zone: ZoneId): String {
        val startLocal = start.atZone(zone)
        val endLocal = end.atZone(zone)
        val startText = startLocal.toLocalTime().format(TIME_FORMAT)
        val endText = endLocal.toLocalTime().format(TIME_FORMAT)
        val endPrefix = if (endLocal.toLocalDate() != startLocal.toLocalDate()) "次日 " else ""
        return "$startText–$endPrefix$endText"
    }

    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
    private const val DEFAULT_SCHEDULE_SECONDS = 3_600L
}