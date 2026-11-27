package org.example.personalagent.ui.agenda

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.display
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

internal fun timeRangeText(entry: Entry): String {
    if (entry.allDay) return "全天"
    val start = entry.startTime ?: return "无时刻"
    val end = entry.endTime ?: return "${start.display()} 开始"
    val endText = if (end.value <= start.value) {
        "次日 ${end.display()}"
    } else {
        end.display()
    }
    return "${start.display()} – $endText"
}

internal fun dateText(date: EntryDate): String =
    date.localDate.format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA))

internal fun shortDateText(date: EntryDate): String =
    date.localDate.format(DateTimeFormatter.ofPattern("MM/dd", Locale.CHINA))

internal fun weekdayText(date: EntryDate): String =
    date.localDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.CHINA)

internal fun weekdayShort(date: EntryDate): String =
    date.localDate.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CHINA)

internal fun dateLabel(date: EntryDate): String = "${dateText(date)} ${weekdayText(date)}"

internal fun statusText(entry: Entry, now: AbsoluteInstant, zone: ZoneId): String? {
    if (entry.allDay) return "全天"
    val start = entry.startInstant(zone) ?: return null
    val end = entry.endInstant(zone)
    val nowInstant = now.toInstant()
    return when {
        nowInstant.isBefore(start) -> "未开始"
        end != null && !nowInstant.isBefore(end) -> "已结束"
        else -> "进行中"
    }
}