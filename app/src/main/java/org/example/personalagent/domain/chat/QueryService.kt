package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.display
import org.example.personalagent.domain.model.label
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.recurrence.RecurrenceExpander
import org.example.personalagent.domain.time.ClarifyReason
import org.example.personalagent.domain.time.TimeParseResult
import org.example.personalagent.domain.time.TimeParser
import org.example.personalagent.platform.clock.ClockProvider
import java.time.Duration
import java.time.LocalDate

sealed interface QueryResolution {
    data class Ready(val plan: DayPlan) : QueryResolution
    data class Clarification(val message: String) : QueryResolution
}

data class DayPlan(
    val date: EntryDate,
    val allDay: List<Entry>,
    val timed: List<Entry>,
    val untimed: List<Entry>
) {
    val isEmpty: Boolean
        get() = allDay.isEmpty() && timed.isEmpty() && untimed.isEmpty()
}

class QueryService(private val clock: ClockProvider) {
    fun resolve(dateText: String?, entries: List<Entry>): QueryResolution {
        if (dateText.isNullOrBlank()) return QueryResolution.Clarification("你想查哪一天？")
        return when (val parsed = TimeParser.parse(dateText, clock.now())) {
            is TimeParseResult.Parsed -> {
                val date = parsed.date
                    ?: return QueryResolution.Clarification("请给出具体日期，例如“明天”。")
                val plan = collect(entries, EntryDate.of(date))
                QueryResolution.Ready(plan)
            }
            is TimeParseResult.Clarify -> QueryResolution.Clarification(clarifyMessage(parsed.reason))
            TimeParseResult.Unrecognized -> QueryResolution.Clarification("请给出具体日期，例如“明天”。")
        }
    }

    fun collect(entries: List<Entry>, date: EntryDate): DayPlan {
        val expanded = entries
            .filter { it.status == EntryStatus.ACTIVE }
            .flatMap { RecurrenceExpander.expand(it, date, date) }
        val allDay = expanded.filter { it.allDay }.sortedBy { it.title }
        val timed = expanded
            .filter { !it.allDay && it.startTime != null }
            .sortedBy { it.startTime?.value ?: Int.MAX_VALUE }
        val untimed = expanded
            .filter { !it.allDay && it.startTime == null }
            .sortedBy { it.title }
        return DayPlan(date, allDay, timed, untimed)
    }

    fun format(plan: DayPlan): String {
        val header = "${plan.date.localDate}（${weekday(plan.date.localDate)}）"
        if (plan.isEmpty) return "$header 没有安排。"
        val lines = mutableListOf(header)
        if (plan.allDay.isNotEmpty()) {
            lines += "全天："
            plan.allDay.forEach { lines += "- ${it.title}（${it.category.label()}）" }
        }
        if (plan.timed.isNotEmpty()) {
            lines += "定时事项："
            plan.timed.forEach { entry ->
                val time = entry.startTime?.display() ?: "无时刻"
                val end = entry.endTime?.display()?.let { "-$it" } ?: ""
                val location = entry.location?.let { "，地点：$it" } ?: ""
                lines += "- $time$end ${entry.title}（${entry.category.label()}$location）"
            }
        }
        if (plan.untimed.isNotEmpty()) {
            lines += "无时刻事项："
            plan.untimed.forEach { lines += "- ${it.title}（${it.category.label()}）" }
        }
        return lines.joinToString("\n")
    }

    fun overduePrompt(entries: List<Entry>, nowDate: LocalDate = clock.today()): String? {
        val today = collect(entries, EntryDate.of(nowDate))
        val zone = clock.zone()
        val nowInstant = clock.now().atZone(zone).toInstant()
        val schedules = today.timed.filter { it.category == EntryCategory.SCHEDULE }
        val overdue = schedules
            .mapNotNull { entry ->
                val start = entry.startInstant(zone) ?: return@mapNotNull null
                if (start <= nowInstant) entry to start else null
            }
            .maxByOrNull { it.second }
            ?: return null
        val next = schedules
            .mapNotNull { entry ->
                val start = entry.startInstant(zone) ?: return@mapNotNull null
                if (start > nowInstant) entry to start else null
            }
            .minByOrNull { it.second }
            ?: return null
        val minutes = Duration.between(nowInstant, next.second).toMinutes()
        if (minutes > 30) return null
        val startText = overdue.first.startTime?.display() ?: return null
        return "今天 $startText 的「${overdue.first.title}」已经开始了，完成了吗？"
    }

    private fun clarifyMessage(reason: ClarifyReason): String = when (reason) {
        ClarifyReason.INVALID_DATE -> "这个日期不存在，请确认具体日期。"
        ClarifyReason.CHINESE_NUMERAL_TIME -> "请确认具体时刻，并给出日期。"
        ClarifyReason.RELATIVE_WEEK_MONTH -> "请给出明确日期，例如“11月27日”。"
        ClarifyReason.INVALID_TIME -> "这个时刻不合法，请重新给出。"
        ClarifyReason.MISSING_CLOCK -> "请给出明确日期，例如“明天”。"
    }

    private fun weekday(date: LocalDate): String = when (date.dayOfWeek.value) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        else -> "周日"
    }
}