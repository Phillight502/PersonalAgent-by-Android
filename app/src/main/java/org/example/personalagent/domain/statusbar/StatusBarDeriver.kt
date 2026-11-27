package org.example.personalagent.domain.statusbar

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

enum class StatusBarState {
    IN_PROGRESS,
    NEXT,
    DAY_ENDED,
    QUIET_DAYS,
    NO_PLANS
}

data class StatusBarContent(
    val state: StatusBarState,
    val title: String,
    val collapsed: String,
    val expanded: String? = null,
    val nextTransition: LocalDateTime? = null
) {
    val key: String
        get() = "$state|$title|$collapsed|${expanded.orEmpty()}"
}

object StatusBarDeriver {
    private const val STATUS_SEPARATOR = " · "
    private const val MAX_UNDATED_TITLES = 2
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
    private val dateFormat = DateTimeFormatter.ofPattern("MM-dd")

    fun derive(entries: List<Entry>, now: LocalDateTime): StatusBarContent {
        val active = entries.filter { it.status == EntryStatus.ACTIVE }
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)

        val running = active
            .filter { isRunning(it, today, now) }
            .sortedBy { it.startTime?.value ?: Int.MAX_VALUE }
        if (running.isNotEmpty()) {
            return inProgressContent(running, active, today, now)
        }

        val todayRemaining = active.filter {
            it.date?.localDate == today && isRemainingToday(it, today, now)
        }
        val next = sortByTime(todayRemaining).firstOrNull()
        if (next != null) {
            return nextContent(next, todayRemaining, active, today, now)
        }

        val todayFixed = active.filter { it.date?.localDate == today }
        val tomorrowFixed = active.filter { it.date?.localDate == tomorrow }
        if (tomorrowFixed.isNotEmpty()) {
            return dayEndedContent(tomorrowFixed, active, today, now)
        }

        val future = active.filter { entry ->
            entry.date?.localDate?.isAfter(tomorrow) == true
        }
        val undated = active.filter { it.date == null }

        if (todayFixed.isNotEmpty()) {
            return endedContent(future, undated, active, today, now)
        }
        if (future.isNotEmpty() || undated.isNotEmpty()) {
            return quietDaysContent(future, undated, active, today, now)
        }
        return StatusBarContent(
            state = StatusBarState.NO_PLANS,
            title = "今日无安排",
            collapsed = "今天没有固定日程，点击安排",
            nextTransition = tomorrow.atStartOfDay()
        )
    }

    fun nextRefreshAt(content: StatusBarContent, now: LocalDateTime): LocalDateTime {
        val fallback = now.plusMinutes(30)
        val transition = content.nextTransition ?: return fallback
        return if (transition.isAfter(now) && transition.isBefore(fallback)) transition else fallback
    }

    private fun inProgressContent(
        running: List<Entry>,
        active: List<Entry>,
        today: LocalDate,
        now: LocalDateTime
    ): StatusBarContent {
        val first = running.first()
        val start = first.startTime ?: return noContent()
        val end = first.endTime ?: return noContent()
        val endAt = runningEndAt(first, today)
        val remainingMinutes = Duration.between(now, endAt).toMinutes()
        val collapsed = buildList {
            add("进行中")
            add("${timeFormat.format(start.toLocalTime())}–${timeFormat.format(end.toLocalTime())}")
            first.location?.takeIf { it.isNotBlank() }?.let { add(it) }
            add(
                if (remainingMinutes < 1) {
                    "即将结束"
                } else {
                    "剩余 ${durationText(remainingMinutes)}"
                }
            )
        }.joinToString(STATUS_SEPARATOR)
        return StatusBarContent(
            state = StatusBarState.IN_PROGRESS,
            title = first.title,
            collapsed = collapsed,
            expanded = if (running.size > 1) "另有 ${running.size - 1} 项进行中" else null,
            nextTransition = nextTransition(active, today, now)
        )
    }

    private fun nextContent(
        next: Entry,
        todayRemaining: List<Entry>,
        active: List<Entry>,
        today: LocalDate,
        now: LocalDateTime
    ): StatusBarContent {
        val collapsed = buildList {
            add("下一项")
            add(todayTimeLabel(next))
            next.location?.takeIf { it.isNotBlank() }?.let { add(it) }
            countdownText(next, today, now)?.let { add(it) }
        }.joinToString(STATUS_SEPARATOR)
        val otherDueToday = todayRemaining.count {
            it.category == EntryCategory.TODO && it.id != next.id
        }
        return StatusBarContent(
            state = StatusBarState.NEXT,
            title = next.title,
            collapsed = collapsed,
            expanded = if (otherDueToday > 0) "另有 $otherDueToday 项待办今日截止" else null,
            nextTransition = nextTransition(active, today, now)
        )
    }

    private fun dayEndedContent(
        tomorrowFixed: List<Entry>,
        active: List<Entry>,
        today: LocalDate,
        now: LocalDateTime
    ): StatusBarContent {
        val first = sortByTime(tomorrowFixed).first()
        return StatusBarContent(
            state = StatusBarState.DAY_ENDED,
            title = "今天的安排都结束了",
            collapsed = "今天的安排都结束了${STATUS_SEPARATOR}${tomorrowLabel(first)}",
            nextTransition = nextTransition(active, today, now)
        )
    }

    private fun endedContent(
        future: List<Entry>,
        undated: List<Entry>,
        active: List<Entry>,
        today: LocalDate,
        now: LocalDateTime
    ): StatusBarContent {
        val nearest = sortByDate(future).firstOrNull()
        val expanded = undatedTitles(undated)
        return StatusBarContent(
            state = StatusBarState.DAY_ENDED,
            title = "今天的安排都结束了",
            collapsed = if (nearest != null) {
                "今天的安排都结束了${STATUS_SEPARATOR}${futureLabel(nearest)}"
            } else {
                "今天的安排都结束了${STATUS_SEPARATOR}明天暂无安排"
            },
            expanded = expanded,
            nextTransition = nextTransition(active, today, now)
        )
    }

    private fun quietDaysContent(
        future: List<Entry>,
        undated: List<Entry>,
        active: List<Entry>,
        today: LocalDate,
        now: LocalDateTime
    ): StatusBarContent {
        val nearest = sortByDate(future).firstOrNull()
        return StatusBarContent(
            state = StatusBarState.QUIET_DAYS,
            title = "近两天没有固定安排",
            collapsed = if (nearest != null) {
                "近两天没有固定安排${STATUS_SEPARATOR}${futureLabel(nearest)}"
            } else {
                "近两天没有固定安排"
            },
            expanded = undatedTitles(undated),
            nextTransition = nextTransition(active, today, now)
        )
    }

    private fun noContent(): StatusBarContent = StatusBarContent(
        state = StatusBarState.NO_PLANS,
        title = "今日无安排",
        collapsed = "今天没有固定日程，点击安排"
    )

    private fun isRunning(entry: Entry, today: LocalDate, now: LocalDateTime): Boolean {
        if (entry.category != EntryCategory.SCHEDULE || entry.allDay) return false
        if (entry.date?.localDate != today) return false
        val start = entry.startTime ?: return false
        val end = entry.endTime ?: return false
        val startAt = today.atTime(start.toLocalTime())
        val endAt = runningEndAt(entry, today)
        return !now.isBefore(startAt) && now.isBefore(endAt)
    }

    private fun runningEndAt(entry: Entry, today: LocalDate): LocalDateTime {
        val start = entry.startTime ?: return today.atStartOfDay()
        val end = entry.endTime ?: return today.atStartOfDay()
        val endAt = today.atTime(end.toLocalTime())
        return if (end.value < start.value) endAt.plusDays(1) else endAt
    }

    private fun isRemainingToday(entry: Entry, today: LocalDate, now: LocalDateTime): Boolean {
        if (entry.allDay) return true
        val start = entry.startTime ?: return true
        return today.atTime(start.toLocalTime()).isAfter(now)
    }

    private fun todayTimeLabel(entry: Entry): String {
        if (entry.allDay) return "全天"
        val start = entry.startTime ?: return "今天内"
        val time = timeFormat.format(start.toLocalTime())
        return if (entry.category == EntryCategory.TODO) "今天 $time 截止" else time
    }

    private fun tomorrowLabel(entry: Entry): String {
        val timeLabel = if (entry.allDay) {
            "全天"
        } else {
            val start = entry.startTime
            if (start == null) {
                "随时"
            } else {
                val time = timeFormat.format(start.toLocalTime())
                if (entry.category == EntryCategory.TODO) "$time 截止" else time
            }
        }
        return "明天 $timeLabel ${entry.title}"
    }

    private fun futureLabel(entry: Entry): String {
        val day = entry.date?.localDate ?: return entry.title
        val timeLabel = if (entry.allDay) {
            "全天"
        } else {
            val start = entry.startTime
            if (start == null) {
                "随时"
            } else {
                val time = timeFormat.format(start.toLocalTime())
                if (entry.category == EntryCategory.TODO) "$time 截止" else time
            }
        }
        return "${dateFormat.format(day)} $timeLabel ${entry.title}"
    }

    private fun countdownText(entry: Entry, today: LocalDate, now: LocalDateTime): String? {
        if (entry.allDay) return null
        val start = entry.startTime ?: return null
        val at = today.atTime(start.toLocalTime())
        if (!at.isAfter(now)) return null
        val minutes = Duration.between(now, at).toMinutes()
        if (minutes < 1) {
            return if (entry.category == EntryCategory.TODO) "即将截止" else "即将开始"
        }
        return "还有 ${durationText(minutes)}"
    }

    private fun nextTransition(
        active: List<Entry>,
        today: LocalDate,
        now: LocalDateTime
    ): LocalDateTime {
        val candidates = mutableListOf<LocalDateTime>()
        active.filter { it.date?.localDate == today }.forEach { entry ->
            if (!entry.allDay) {
                entry.startTime?.let { start ->
                    val at = today.atTime(start.toLocalTime())
                    if (at.isAfter(now)) candidates += at
                }
                if (entry.category == EntryCategory.SCHEDULE &&
                    entry.startTime != null &&
                    entry.endTime != null
                ) {
                    val endAt = runningEndAt(entry, today)
                    if (endAt.isAfter(now)) candidates += endAt
                }
            }
        }
        candidates += today.plusDays(1).atStartOfDay()
        return candidates.minOrNull() ?: today.plusDays(1).atStartOfDay()
    }

    private fun sortByTime(entries: List<Entry>): List<Entry> = entries.sortedWith(
        compareBy<Entry> { if (it.allDay || it.startTime == null) 1 else 0 }
            .thenBy { it.startTime?.value ?: Int.MAX_VALUE }
            .thenBy { it.title }
    )

    private fun sortByDate(entries: List<Entry>): List<Entry> = entries.sortedWith(
        compareBy<Entry> { it.date?.epochDay ?: Long.MAX_VALUE }
            .thenBy { if (it.allDay || it.startTime == null) 1 else 0 }
            .thenBy { it.startTime?.value ?: Int.MAX_VALUE }
            .thenBy { it.title }
    )

    private fun undatedTitles(entries: List<Entry>): String? {
        val titles = entries.sortedBy { it.title }.map { it.title }.take(MAX_UNDATED_TITLES)
        return if (titles.isEmpty()) null else "无期限：${titles.joinToString("、")}"
    }

    private fun durationText(minutes: Long): String {
        val hours = minutes / 60
        val rest = minutes % 60
        return when {
            hours == 0L -> "$rest 分钟"
            rest == 0L -> "$hours 小时"
            else -> "$hours 小时 $rest 分钟"
        }
    }
}