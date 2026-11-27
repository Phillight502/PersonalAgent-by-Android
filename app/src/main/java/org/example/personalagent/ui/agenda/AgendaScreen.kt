package org.example.personalagent.ui.agenda

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.example.personalagent.domain.board.CountdownFormatter
import org.example.personalagent.domain.board.DayDashboardSource
import org.example.personalagent.domain.board.DashboardSection
import org.example.personalagent.domain.board.EntryTiming
import org.example.personalagent.domain.board.HeroCard
import org.example.personalagent.domain.conflict.ConflictEngine
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.model.label
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.recurrence.RecurrenceExpander
import org.example.personalagent.domain.repository.EntryRepository
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.domain.week.WeekTimelineBuilder
import org.example.personalagent.platform.clock.ClockProvider
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaScreen(
    entryRepository: EntryRepository,
    settingsRepository: SettingsRepository,
    clock: ClockProvider,
    onOpenEditor: (String?, EntryDate) -> Unit,
    onOpenArchive: () -> Unit
) {
    val zone = clock.zone()
    var selectedEpochDay by rememberSaveable { mutableStateOf(clock.today().toEpochDay()) }
    val selectedDate = remember(selectedEpochDay) { EntryDate.ofEpochDay(selectedEpochDay) }
    var filterName by rememberSaveable { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Entry?>(null) }
    var now by remember { mutableStateOf(AbsoluteInstant.of(clock.now(), zone)) }
    var modeName by rememberSaveable { mutableStateOf(AgendaMode.DAY) }
    var weekStartEpochDay by rememberSaveable {
        mutableStateOf(WeekTimelineBuilder.weekStart(EntryDate.ofEpochDay(selectedEpochDay)).epochDay)
    }
    var weekSection by rememberSaveable { mutableStateOf(WeekSection.SCHEDULE) }
    val settings by settingsRepository.settings.collectAsState(initial = Settings.defaults())
    val isToday = selectedDate.localDate == clock.today()
    val scope = rememberCoroutineScope()
    val dashboardSource = remember(clock) { DayDashboardSource(clock) }

    LaunchedEffect(selectedEpochDay, isToday, modeName) {
        if (modeName == AgendaMode.DAY && isToday) {
            while (isActive) {
                now = AbsoluteInstant.of(clock.now(), zone)
                delay(1_000L)
            }
        }
    }

    val allEntries by entryRepository.observeAll().collectAsState(initial = emptyList())
    val dayInstances = remember(allEntries, selectedEpochDay) {
        val date = EntryDate.ofEpochDay(selectedEpochDay)
        allEntries
            .filter { it.status == EntryStatus.ACTIVE }
            .flatMap { RecurrenceExpander.expand(it, date, date) }
    }
    val filtered = remember(dayInstances, filterName) {
        val category = filterName?.let { EntryCategory.valueOf(it) }
        if (category == null) dayInstances else dayInstances.filter { it.category == category }
    }
    val dashboard = remember(filtered, selectedEpochDay, now) {
        dashboardSource.build(filtered, selectedDate, now)
    }
    val conflictLabels = remember(dayInstances, settings.bufferMinutes) {
        dayInstances.associate { entry ->
            val report = ConflictEngine.evaluate(entry, dayInstances, settings.bufferMinutes, zone)
            val label = when {
                report.hardConflicts.isNotEmpty() -> "时间冲突"
                report.softConflicts.isNotEmpty() -> "排得紧"
                else -> null
            }
            entry.id to label
        }
    }
    val weekStart = remember(weekStartEpochDay) { EntryDate.ofEpochDay(weekStartEpochDay) }
    val weekTimeline = remember(allEntries, weekStart, settings.bufferMinutes) {
        val weekEnd = weekStart.plusDays(6)
        val instances = allEntries
            .filter { it.status == EntryStatus.ACTIVE }
            .flatMap { RecurrenceExpander.expand(it, weekStart, weekEnd) }
        WeekTimelineBuilder.build(
            weekStart = weekStart,
            instances = instances,
            todoEntries = allEntries,
            bufferMinutes = settings.bufferMinutes,
            zone = zone
        )
    }
    val isEmpty = dashboard.hero == null &&
        dashboard.allDayEntries.isEmpty() &&
        dashboard.sections.all { it.entries.isEmpty() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            AgendaModeSelector(
                selected = modeName,
                onSelect = { mode ->
                    modeName = mode
                    if (mode == AgendaMode.WEEK) {
                        weekStartEpochDay = WeekTimelineBuilder.weekStart(selectedDate).epochDay
                    }
                }
            )
            if (modeName == AgendaMode.WEEK) {
                WeekAgendaView(
                    timeline = weekTimeline,
                    weekStart = weekStart,
                    section = weekSection,
                    today = clock.today(),
                    onSectionChange = { weekSection = it },
                    onPreviousWeek = { weekStartEpochDay -= 7 },
                    onNextWeek = { weekStartEpochDay += 7 },
                    onThisWeek = {
                        weekStartEpochDay = WeekTimelineBuilder
                            .weekStart(EntryDate.ofEpochDay(clock.today().toEpochDay()))
                            .epochDay
                    },
                    onOpenArchive = onOpenArchive,
                    onEdit = { entryId, date -> onOpenEditor(entryId, date) }
                )
            } else {
                DateHeader(
                    date = selectedDate,
                    isToday = dashboard.isToday,
                    onPrevious = { selectedEpochDay -= 1 },
                    onNext = { selectedEpochDay += 1 },
                    onToday = { selectedEpochDay = clock.today().toEpochDay() },
                    onPickDate = { showDatePicker = true },
                    onOpenArchive = onOpenArchive
                )
                CategoryFilters(selected = filterName, onSelect = { filterName = it })
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dashboard.hero?.let { hero ->
                        val heroEntry = when (hero) {
                            is HeroCard.InProgress -> hero.entry
                            is HeroCard.Upcoming -> hero.entry
                        }
                        item(key = "hero") {
                            HeroCardItem(
                                hero = hero,
                                conflictLabel = conflictLabels[heroEntry.id],
                                onEdit = { onOpenEditor(heroEntry.id, selectedDate) },
                                onComplete = {
                                    scope.launch {
                                        entryRepository.setStatus(heroEntry.id, EntryStatus.COMPLETED)
                                    }
                                },
                                onCancel = {
                                    scope.launch {
                                        entryRepository.setStatus(heroEntry.id, EntryStatus.CANCELLED)
                                    }
                                },
                                onDelete = { pendingDelete = heroEntry }
                            )
                        }
                    }
                    if (dashboard.allDayEntries.isNotEmpty()) {
                        item(key = "all-day-header") { SectionHeader("全天/待定") }
                        items(dashboard.allDayEntries, key = { it.id }) { entry ->
                            EntryRow(
                                entry = entry,
                                isToday = dashboard.isToday,
                                now = now,
                                zone = zone,
                                showCompleteButton = EntryTiming.isPast(entry, selectedDate, clock.today(), now, zone),
                                conflictLabel = conflictLabels[entry.id],
                                onEdit = { onOpenEditor(entry.id, selectedDate) },
                                onComplete = { scope.launch { entryRepository.setStatus(entry.id, EntryStatus.COMPLETED) } },
                                onCancel = { scope.launch { entryRepository.setStatus(entry.id, EntryStatus.CANCELLED) } },
                                onDelete = { pendingDelete = entry }
                            )
                        }
                    }
                    dashboard.sections.forEach { section ->
                        if (section.entries.isNotEmpty()) {
                            item(key = "section-${section.title}") { SectionHeader(section.title) }
                            items(section.entries, key = { it.id }) { entry ->
                                EntryRow(
                                    entry = entry,
                                    isToday = dashboard.isToday,
                                    now = now,
                                    zone = zone,
                                    showCompleteButton = EntryTiming.isPast(entry, selectedDate, clock.today(), now, zone),
                                    conflictLabel = conflictLabels[entry.id],
                                    onEdit = { onOpenEditor(entry.id, selectedDate) },
                                    onComplete = { scope.launch { entryRepository.setStatus(entry.id, EntryStatus.COMPLETED) } },
                                    onCancel = { scope.launch { entryRepository.setStatus(entry.id, EntryStatus.CANCELLED) } },
                                    onDelete = { pendingDelete = entry }
                                )
                            }
                        }
                    }
                    if (isEmpty) {
                        item(key = "empty") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("这一天没有安排", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        if (modeName == AgendaMode.DAY) {
            FloatingActionButton(
                onClick = { onOpenEditor(null, selectedDate) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "新建条目")
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.epochDay * MILLIS_PER_DAY
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedEpochDay = Math.floorDiv(millis, MILLIS_PER_DAY)
                        }
                        showDatePicker = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除条目") },
            text = { Text("删除后不可恢复，确定删除「${entry.title}」吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        scope.launch { entryRepository.delete(entry.id) }
                    }
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun AgendaModeSelector(selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = selected == AgendaMode.DAY,
            onClick = { onSelect(AgendaMode.DAY) },
            label = { Text("日") }
        )
        FilterChip(
            selected = selected == AgendaMode.WEEK,
            onClick = { onSelect(AgendaMode.WEEK) },
            label = { Text("周") }
        )
    }
}

private object AgendaMode {
    const val DAY = "DAY"
    const val WEEK = "WEEK"
}

@Composable
private fun DateHeader(
    date: EntryDate,
    isToday: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onPickDate: () -> Unit,
    onOpenArchive: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "前一天")
        }
        Column(
            modifier = Modifier.weight(1f).clickable { onPickDate() }
        ) {
            Text(
                text = if (isToday) "今天" else "日程",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = dateText(date),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = weekdayText(date),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!isToday) {
            TextButton(onClick = onToday) { Text("回到今天") }
        }
        IconButton(onClick = onNext) {
            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "后一天")
        }
        IconButton(onClick = onOpenArchive) {
            Icon(Icons.Filled.List, contentDescription = "已归档")
        }
    }
}

@Composable
private fun CategoryFilters(selected: String?, onSelect: (String?) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text("全部") }
        )
        EntryCategory.entries.forEach { category ->
            FilterChip(
                selected = selected == category.name,
                onClick = { onSelect(category.name) },
                label = { Text(category.label()) }
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroCardItem(
    hero: HeroCard,
    conflictLabel: String?,
    onEdit: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val entry = when (hero) {
        is HeroCard.InProgress -> hero.entry
        is HeroCard.Upcoming -> hero.entry
    }
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Card(
            modifier = Modifier.fillMaxWidth().combinedClickable(
                onClick = {},
                onLongClick = { menuOpen = true }
            ),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (hero is HeroCard.InProgress) "进行中" else "下一条",
                    style = MaterialTheme.typography.labelMedium
                )
                Text(text = entry.title, style = MaterialTheme.typography.headlineSmall)
                Text(text = timeRangeText(entry), style = MaterialTheme.typography.bodyMedium)
                conflictLabel?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                entry.location?.takeIf { it.isNotBlank() }?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyMedium)
                }
                when (hero) {
                    is HeroCard.InProgress -> {
                        Text(
                            text = "距结束 ${CountdownFormatter.format(hero.remainingSeconds)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        LinearProgressIndicator(
                            progress = { hero.progress },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        )
                    }
                    is HeroCard.Upcoming -> {
                        Text(
                            text = "距开始 ${CountdownFormatter.format(hero.remainingSeconds)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            DropdownMenuItem(
                text = { Text("编辑") },
                onClick = {
                    menuOpen = false
                    onEdit()
                }
            )
            DropdownMenuItem(
                text = { Text("完成") },
                onClick = {
                    menuOpen = false
                    onComplete()
                }
            )
            DropdownMenuItem(
                text = { Text("取消") },
                onClick = {
                    menuOpen = false
                    onCancel()
                }
            )
            DropdownMenuItem(
                text = { Text("删除") },
                onClick = {
                    menuOpen = false
                    onDelete()
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(
    entry: Entry,
    isToday: Boolean,
    now: AbsoluteInstant,
    zone: ZoneId,
    showCompleteButton: Boolean,
    conflictLabel: String?,
    onEdit: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = onEdit,
            onLongClick = { menuOpen = true }
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = entry.title, style = MaterialTheme.typography.titleMedium)
                Text(text = timeRangeText(entry), style = MaterialTheme.typography.bodySmall)
                entry.location?.takeIf { it.isNotBlank() }?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall)
                }
                if (isToday) {
                    statusText(entry, now, zone)?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                conflictLabel?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (showCompleteButton) {
                IconButton(onClick = onComplete) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "标记完成",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = entry.category.label(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("编辑") },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("完成") },
                        onClick = {
                            menuOpen = false
                            onComplete()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("取消") },
                        onClick = {
                            menuOpen = false
                            onCancel()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("删除") },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L