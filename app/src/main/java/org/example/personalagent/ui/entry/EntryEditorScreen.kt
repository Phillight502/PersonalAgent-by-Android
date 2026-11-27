package org.example.personalagent.ui.entry

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.example.personalagent.domain.conflict.ConflictEngine
import org.example.personalagent.domain.conflict.ConflictReport
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryPriority
import org.example.personalagent.domain.model.EntryScope
import org.example.personalagent.domain.model.EntrySource
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.RepeatRule
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.model.CategorySuggestion
import org.example.personalagent.domain.model.CategorySuggestionRules
import org.example.personalagent.domain.model.definition
import org.example.personalagent.domain.model.display
import org.example.personalagent.domain.model.label
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.model.time.RemindBefore
import org.example.personalagent.domain.recurrence.RecurrenceExpander
import org.example.personalagent.domain.repository.EntryRepository
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.platform.clock.ClockProvider
import org.example.personalagent.ui.agenda.dateLabel
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorScreen(
    entryId: String?,
    initialDate: EntryDate,
    entryRepository: EntryRepository,
    settingsRepository: SettingsRepository,
    clock: ClockProvider,
    onDone: () -> Unit,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val settings by settingsRepository.settings.collectAsState(initial = Settings.defaults())
    var loadedId by rememberSaveable { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(entryId != null) }
    var existing by remember { mutableStateOf<Entry?>(null) }
    var categoryName by rememberSaveable { mutableStateOf(EntryCategory.SCHEDULE.name) }
    var title by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var dateEpochDay by rememberSaveable { mutableStateOf(initialDate.epochDay) }
    var hasDate by rememberSaveable { mutableStateOf(true) }
    var startMinute by rememberSaveable { mutableStateOf(-1) }
    var endMinute by rememberSaveable { mutableStateOf(-1) }
    var allDay by rememberSaveable { mutableStateOf(false) }
    var location by rememberSaveable { mutableStateOf("") }
    var participants by rememberSaveable { mutableStateOf("") }
    var scopeName by rememberSaveable { mutableStateOf(EntryScope.PERSONAL.name) }
    var priorityName by rememberSaveable { mutableStateOf(EntryPriority.NORMAL.name) }
    var repeatName by rememberSaveable { mutableStateOf(RepeatRule.NONE.name) }
    var reminderEnabled by rememberSaveable { mutableStateOf(false) }
    var remindBeforeText by rememberSaveable { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var suggestion by remember { mutableStateOf<CategorySuggestion?>(null) }
    var conflictPreview by remember { mutableStateOf<ConflictReport?>(null) }
    var skipConflictCheck by remember { mutableStateOf(false) }

    LaunchedEffect(entryId) {
        if (entryId != null && loadedId != entryId) {
            val entry = entryRepository.getById(entryId)
            if (entry == null) {
                error = "条目不存在"
            } else {
                existing = entry
                categoryName = entry.category.name
                title = entry.title
                note = entry.note.orEmpty()
                hasDate = entry.date != null
                entry.date?.let { dateEpochDay = it.epochDay }
                startMinute = entry.startTime?.value ?: -1
                endMinute = entry.endTime?.value ?: -1
                allDay = entry.allDay
                location = entry.location.orEmpty()
                participants = entry.participants.orEmpty()
                scopeName = entry.scope.name
                priorityName = entry.priority.name
                repeatName = entry.repeatRule.name
                reminderEnabled = entry.reminderEnabled
                remindBeforeText = entry.remindBefore?.minutes?.toString().orEmpty()
            }
            loadedId = entryId
        }
        loading = false
    }

    val category = EntryCategory.valueOf(categoryName)
    val dateOptional = category == EntryCategory.PLAN || category == EntryCategory.WISH
    val showTimeFields = category != EntryCategory.WISH && !allDay

    fun performSave() {
        error = null
        if (title.isBlank()) {
            error = "标题不能为空"
            return
        }
        val parsedRemind = if (remindBeforeText.isBlank()) null else remindBeforeText.toIntOrNull()
        if (remindBeforeText.isNotBlank() && (parsedRemind == null || parsedRemind < 0)) {
            error = "提前量必须是非负整数"
            return
        }
        val date = when {
            category == EntryCategory.TODO && !hasDate -> EntryDate.of(clock.today())
            !hasDate -> null
            else -> EntryDate.ofEpochDay(dateEpochDay)
        }
        if (category == EntryCategory.SCHEDULE && date == null) {
            error = "日程必须选择日期"
            return
        }
        val useTime = category != EntryCategory.WISH && !allDay
        val start = if (useTime && startMinute >= 0) MinuteOfDay(startMinute) else null
        val end = if (useTime && endMinute >= 0) MinuteOfDay(endMinute) else null
        val reminderAllowed = category != EntryCategory.WISH
        val titleValue = title.trim()
        val noteValue = note.takeIf { it.isNotBlank() }
        val locationValue = location.takeIf { it.isNotBlank() }
        val participantsValue = participants.takeIf { it.isNotBlank() }
        val scopeValue = EntryScope.valueOf(scopeName)
        val priorityValue = EntryPriority.valueOf(priorityName)
        val repeatValue = RepeatRule.valueOf(repeatName)
        val allDayValue = if (category == EntryCategory.WISH) false else allDay
        val reminderEnabledValue = reminderAllowed && reminderEnabled
        val remindBeforeValue = if (reminderEnabledValue) {
            parsedRemind?.let { RemindBefore(it) }
        } else {
            null
        }

        scope.launch {
            saving = true
            try {
                val base = existing ?: entryId?.let { entryRepository.getById(it) }
                if (entryId != null && base == null) {
                    error = "条目不存在"
                    return@launch
                }
                val now = AbsoluteInstant.of(clock.now(), clock.zone())
                val entry = Entry(
                    id = base?.id ?: UUID.randomUUID().toString(),
                    category = category,
                    title = titleValue,
                    note = noteValue,
                    date = date,
                    startTime = start,
                    endTime = end,
                    allDay = allDayValue,
                    location = locationValue,
                    participants = participantsValue,
                    scope = scopeValue,
                    priority = priorityValue,
                    repeatRule = repeatValue,
                    reminderEnabled = reminderEnabledValue,
                    remindBefore = remindBeforeValue,
                    status = base?.status ?: EntryStatus.ACTIVE,
                    source = base?.source ?: EntrySource.MANUAL,
                    sourceImageUri = base?.sourceImageUri,
                    createdAt = base?.createdAt ?: now,
                    updatedAt = now,
                    completedAt = base?.completedAt
                )
                val entryDate = entry.date
                if (!skipConflictCheck &&
                    entry.category == EntryCategory.SCHEDULE &&
                    entryDate != null &&
                    !entry.allDay &&
                    entry.startTime != null
                ) {
                    val endDate = entryDate.plusDays(1)
                    val expanded = entryRepository.observeAll().first()
                        .filter { it.status == EntryStatus.ACTIVE }
                        .flatMap { RecurrenceExpander.expand(it, entryDate, endDate) }
                    val report = ConflictEngine.evaluate(
                        candidate = entry,
                        existing = expanded,
                        bufferMinutes = settings.bufferMinutes,
                        zone = clock.zone(),
                        excludeId = entry.id
                    )
                    if (report.hasIssues) {
                        conflictPreview = report
                        return@launch
                    }
                }
                if (base == null) {
                    entryRepository.create(entry)
                } else {
                    entryRepository.update(entry)
                }
                onDone()
            } catch (e: IllegalArgumentException) {
                error = e.message ?: "保存失败"
            } catch (e: Exception) {
                error = "保存失败：${e.message ?: "未知错误"}"
            } finally {
                skipConflictCheck = false
                saving = false
            }
        }
    }

    fun requestSave() {
        error = null
        if (title.isBlank()) {
            error = "标题不能为空"
            return
        }
        val parsedRemind = if (remindBeforeText.isBlank()) null else remindBeforeText.toIntOrNull()
        if (remindBeforeText.isNotBlank() && (parsedRemind == null || parsedRemind < 0)) {
            error = "提前量必须是非负整数"
            return
        }
        val detected = CategorySuggestionRules.suggest(
            category = category,
            hasDate = hasDate,
            allDay = allDay,
            startMinute = startMinute,
            endMinute = endMinute
        )
        if (detected != null) {
            suggestion = detected
            return
        }
        performSave()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (entryId == null) "新建条目" else "编辑条目") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Filled.Close, contentDescription = "取消")
                    }
                }
            )
        }
    ) { padding ->
        if (loading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EntryCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { categoryName = item.name },
                            label = { Text(item.label()) }
                        )
                    }
                }

                Text(
                    text = category.definition(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (hasDate) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(dateLabel(EntryDate.ofEpochDay(dateEpochDay)))
                    }
                } else {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("选择日期")
                    }
                }

                if (dateOptional) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("无日期", modifier = Modifier.weight(1f))
                        Switch(checked = !hasDate, onCheckedChange = { hasDate = !it })
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("全天", modifier = Modifier.weight(1f))
                    Switch(
                        checked = allDay && category != EntryCategory.WISH,
                        enabled = category != EntryCategory.WISH,
                        onCheckedChange = { allDay = it }
                    )
                }

                if (showTimeFields) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showStartPicker = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (startMinute >= 0) MinuteOfDay(startMinute).display()
                                else "开始时刻"
                            )
                        }
                        OutlinedButton(
                            onClick = { showEndPicker = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (endMinute >= 0) MinuteOfDay(endMinute).display()
                                else "结束时刻"
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("地点") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = participants,
                    onValueChange = { participants = it },
                    label = { Text("参与人物") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("范围", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntryScope.entries.forEach { item ->
                        FilterChip(
                            selected = scopeName == item.name,
                            onClick = { scopeName = item.name },
                            label = { Text(item.label()) }
                        )
                    }
                }

                Text("优先级", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntryPriority.entries.forEach { item ->
                        FilterChip(
                            selected = priorityName == item.name,
                            onClick = { priorityName = item.name },
                            label = { Text(item.label()) }
                        )
                    }
                }

                Text("重复", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RepeatRule.entries.forEach { item ->
                        FilterChip(
                            selected = repeatName == item.name,
                            onClick = { repeatName = item.name },
                            label = { Text(item.label()) }
                        )
                    }
                }

                if (category != EntryCategory.WISH) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("提醒", modifier = Modifier.weight(1f))
                        Switch(
                            checked = reminderEnabled,
                            onCheckedChange = { reminderEnabled = it }
                        )
                    }
                    if (reminderEnabled) {
                        OutlinedTextField(
                            value = remindBeforeText,
                            onValueChange = { remindBeforeText = it },
                            label = { Text("提前量（分钟，留空为准点）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                        Text("取消")
                    }
                    Button(
                        onClick = { requestSave() },
                        enabled = !saving,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (saving) "保存中" else "保存")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateEpochDay * MILLIS_PER_DAY
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            dateEpochDay = Math.floorDiv(millis, MILLIS_PER_DAY)
                            hasDate = true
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

    if (showStartPicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = if (startMinute >= 0) startMinute / 60 else clock.now().hour,
            initialMinute = if (startMinute >= 0) startMinute % 60 else 0,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showStartPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        startMinute = timePickerState.hour * 60 + timePickerState.minute
                        showStartPicker = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showStartPicker = false }) { Text("取消") }
            },
            text = { TimePicker(state = timePickerState) }
        )
    }

    if (showEndPicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = if (endMinute >= 0) endMinute / 60 else clock.now().hour,
            initialMinute = if (endMinute >= 0) endMinute % 60 else 0,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showEndPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        endMinute = timePickerState.hour * 60 + timePickerState.minute
                        showEndPicker = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showEndPicker = false }) { Text("取消") }
            },
            text = { TimePicker(state = timePickerState) }
        )
    }

    suggestion?.let { current ->
        AlertDialog(
            onDismissRequest = { suggestion = null },
            title = { Text("类别建议") },
            text = { Text(current.message) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    current.targets.forEach { target ->
                        TextButton(
                            onClick = {
                                categoryName = target.name
                                suggestion = null
                            }
                        ) { Text("改为${target.label()}") }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        suggestion = null
                        performSave()
                    }
                ) { Text("保持当前并保存") }
            }
        )
    }

    conflictPreview?.let { report ->
        AlertDialog(
            onDismissRequest = { conflictPreview = null },
            title = { Text("保存前提示") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    report.hardConflicts.forEach {
                        Text(it.message, color = MaterialTheme.colorScheme.error)
                    }
                    report.softConflicts.forEach {
                        Text(it.message)
                    }
                    if (report.allDayEntries.isNotEmpty()) {
                        Text(
                            "当天还有全天事项：" +
                                report.allDayEntries.joinToString("、") { it.title }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        conflictPreview = null
                        skipConflictCheck = true
                        performSave()
                    }
                ) { Text("继续保存") }
            },
            dismissButton = {
                TextButton(onClick = { conflictPreview = null }) { Text("返回修改") }
            }
        )
    }
}

private const val MILLIS_PER_DAY = 86_400_000L