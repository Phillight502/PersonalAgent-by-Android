package org.example.personalagent.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.label
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.week.WeekDayPart
import org.example.personalagent.domain.week.WeekDayTimeline
import org.example.personalagent.domain.week.WeekEntryLayout
import org.example.personalagent.domain.week.WeekTimeline
import org.example.personalagent.domain.week.WeekTodoGroup
import org.example.personalagent.ui.theme.DeleteRed
import org.example.personalagent.ui.theme.Ink
import org.example.personalagent.ui.theme.WeekCardPalette
import java.time.LocalDate

object WeekSection {
    const val SCHEDULE = "SCHEDULE"
    const val TODO = "TODO"
}

@Composable
fun WeekAgendaView(
    timeline: WeekTimeline,
    weekStart: EntryDate,
    section: String,
    today: LocalDate,
    onSectionChange: (String) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onThisWeek: () -> Unit,
    onOpenArchive: () -> Unit,
    onEdit: (String, EntryDate) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        WeekToolbar(
            weekStart = weekStart,
            today = today,
            onPreviousWeek = onPreviousWeek,
            onNextWeek = onNextWeek,
            onThisWeek = onThisWeek,
            onOpenArchive = onOpenArchive
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = section == WeekSection.SCHEDULE,
                onClick = { onSectionChange(WeekSection.SCHEDULE) },
                label = { Text("日程") }
            )
            FilterChip(
                selected = section == WeekSection.TODO,
                onClick = { onSectionChange(WeekSection.TODO) },
                label = { Text("待办") }
            )
        }
        if (section == WeekSection.TODO) {
            WeekTodoList(
                groups = timeline.todoGroups,
                weekStart = weekStart,
                onEdit = onEdit,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
            WeekScheduleGrid(
                timeline = timeline,
                today = today,
                onEdit = onEdit,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }
}

@Composable
private fun WeekToolbar(
    weekStart: EntryDate,
    today: LocalDate,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onThisWeek: () -> Unit,
    onOpenArchive: () -> Unit
) {
    val weekEnd = EntryDate.ofEpochDay(weekStart.epochDay + 6)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPreviousWeek, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "上一周", modifier = Modifier.size(20.dp))
        }
        Text(
            text = "${shortDateText(weekStart)} – ${shortDateText(weekEnd)}",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        if (weekStart.localDate != mondayOf(today)) {
            TextButton(
                onClick = onThisWeek,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Text("本周", style = MaterialTheme.typography.labelMedium)
            }
        }
        IconButton(onClick = onNextWeek, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "下一周", modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onOpenArchive, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.List, contentDescription = "已归档", modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun WeekScheduleGrid(
    timeline: WeekTimeline,
    today: LocalDate,
    onEdit: (String, EntryDate) -> Unit,
    modifier: Modifier
) {
    Column(modifier.fillMaxSize()) {
        DayHeaderRow(timeline, today)
        Row(Modifier.fillMaxWidth().weight(1f)) {
            TimeBandAxis()
            timeline.days.forEach { day ->
                DayColumn(day, day.date.localDate == today, onEdit)
            }
        }
    }
}

@Composable
private fun DayHeaderRow(timeline: WeekTimeline, today: LocalDate) {
    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
        Spacer(Modifier.width(AXIS_WIDTH))
        timeline.days.forEach { day ->
            val isToday = day.date.localDate == today
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = weekdayShort(day.date),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isToday) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Text(
                    text = shortDateText(day.date),
                    fontSize = 8.sp,
                    color = if (isToday) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun TimeBandAxis() {
    val lineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    Column(Modifier.width(AXIS_WIDTH).fillMaxHeight()) {
        WeekDayPart.ordered.forEach { part ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .drawBehind {
                        if (part != WeekDayPart.MORNING) {
                            drawLine(
                                color = lineColor,
                                start = Offset(0f, 0f),
                                end = Offset(size.width, 0f),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                    .padding(top = 2.dp)
            ) {
                Text(
                    text = part.label(),
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = part.rangeText(),
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun RowScope.DayColumn(
    day: WeekDayTimeline,
    isToday: Boolean,
    onEdit: (String, EntryDate) -> Unit
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .background(
                if (isToday) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                } else {
                    Color.Transparent
                }
            )
    ) {
        WeekDayPart.ordered.forEach { part ->
            DayPartColumn(
                day = day,
                part = part,
                onEdit = onEdit,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DayPartColumn(
    day: WeekDayTimeline,
    part: WeekDayPart,
    onEdit: (String, EntryDate) -> Unit,
    modifier: Modifier
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val entries = day.entries.filter { it.dayPart == part }
    Column(
        modifier = modifier.drawBehind {
            if (part != WeekDayPart.MORNING) {
                drawLine(
                    color = lineColor,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }
    ) {
        entries.forEach { layout ->
            WeekEntryCard(
                layout = layout,
                date = day.date,
                color = WeekCardPalette[layout.colorIndex % WeekCardPalette.size],
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 1.dp, vertical = 1.dp),
                onEdit = onEdit
            )
        }
    }
}

@Composable
private fun WeekEntryCard(
    layout: WeekEntryLayout,
    date: EntryDate,
    color: Color,
    modifier: Modifier,
    onEdit: (String, EntryDate) -> Unit
) {
    val entry = layout.entry
    Card(
        modifier = modifier.clickable { onEdit(entry.id, date) },
        shape = RoundedCornerShape(6.dp),
        colors = CardDefaults.cardColors(containerColor = color),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 2.dp)) {
            val showTitle = maxHeight >= 12.dp
            val titleLines = if (maxHeight >= 30.dp) 2 else 1
            val showTime = maxHeight >= 24.dp
            val showLocation = maxHeight >= 36.dp && !entry.location.isNullOrBlank()
            val showConflict = maxHeight >= 46.dp && (layout.hardConflict || layout.softWarning)
            if (showTitle) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = entry.title,
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        maxLines = titleLines,
                        overflow = TextOverflow.Ellipsis,
                        color = Ink
                    )
                    if (showTime) {
                        Text(
                            text = cardTimeText(layout),
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Ink.copy(alpha = 0.75f)
                        )
                    }
                    if (showLocation) {
                        Text(
                            text = entry.location.orEmpty(),
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Ink.copy(alpha = 0.75f)
                        )
                    }
                    if (showConflict) {
                        Text(
                            text = if (layout.hardConflict) "冲突" else "紧",
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            maxLines = 1,
                            color = DeleteRed
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekTodoList(
    groups: List<WeekTodoGroup>,
    weekStart: EntryDate,
    onEdit: (String, EntryDate) -> Unit,
    modifier: Modifier
) {
    if (groups.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("本周没有无时间的待办", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        groups.forEach { group ->
            item(key = "group-${group.date?.epochDay ?: "none"}") {
                Text(
                    text = group.date?.let { shortDateText(it) } ?: "无日期",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(group.entries, key = { "${it.id}-${group.date?.epochDay}" }) { entry ->
                WeekTodoCard(entry, group.date ?: weekStart, onEdit)
            }
        }
    }
}

@Composable
private fun WeekTodoCard(
    entry: Entry,
    date: EntryDate,
    onEdit: (String, EntryDate) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onEdit(entry.id, date) }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(entry.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${entry.category.label()} · 无时间",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun WeekDayPart.label(): String = when (this) {
    WeekDayPart.MORNING -> "上午"
    WeekDayPart.AFTERNOON -> "下午"
    WeekDayPart.EVENING -> "晚上"
}

private fun WeekDayPart.rangeText(): String = when (this) {
    WeekDayPart.MORNING -> "00–12"
    WeekDayPart.AFTERNOON -> "12–18"
    WeekDayPart.EVENING -> "18–24"
}

private fun cardTimeText(layout: WeekEntryLayout): String {
    val start = layout.entry.startTime?.value ?: layout.startMinute
    return if (layout.continuesNextDay) {
        "${minuteText(start)} 次日"
    } else {
        minuteText(start)
    }
}

private fun minuteText(value: Int): String {
    val hour = (value / 60).toString().padStart(2, '0')
    val minute = (value % 60).toString().padStart(2, '0')
    return "$hour:$minute"
}

private fun mondayOf(date: LocalDate): LocalDate =
    date.minusDays((date.dayOfWeek.value - 1).toLong())

private val AXIS_WIDTH = 42.dp