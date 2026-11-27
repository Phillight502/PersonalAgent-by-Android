package org.example.personalagent.ui.memory

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.example.personalagent.domain.model.Memory
import org.example.personalagent.domain.model.MemoryCategory
import org.example.personalagent.domain.model.Ulid
import org.example.personalagent.domain.model.label
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.repository.MemoryRepository
import org.example.personalagent.platform.clock.ClockProvider
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MILLIS_PER_DAY = 86_400_000L
private val ANNUAL_FORMAT = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
private val FULL_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryEditorScreen(
    memoryId: String?,
    memoryRepository: MemoryRepository,
    clock: ClockProvider,
    onDone: () -> Unit,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(memoryId != null) }
    var existing by remember { mutableStateOf<Memory?>(null) }
    var categoryName by rememberSaveable { mutableStateOf(MemoryCategory.NOTE.name) }
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var hasAnniversaryDate by rememberSaveable { mutableStateOf(false) }
    var anniversaryEpochDay by rememberSaveable { mutableStateOf(clock.today().toEpochDay()) }
    var anniversaryYearly by rememberSaveable { mutableStateOf(true) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(memoryId) {
        if (memoryId != null && existing == null) {
            val memory = memoryRepository.getById(memoryId)
            if (memory == null) {
                error = "记忆不存在"
            } else {
                existing = memory
                categoryName = memory.category.name
                title = memory.title.orEmpty()
                content = memory.content
                memory.anniversaryMonthDay?.let { value ->
                    val month = value / 100
                    val day = value % 100
                    val year = clock.today().year
                    anniversaryEpochDay = runCatching { EntryDate.of(year, month, day).epochDay }
                        .getOrElse { EntryDate.of(2000, month, day).epochDay }
                    hasAnniversaryDate = true
                    anniversaryYearly = true
                }
                memory.anniversaryDate?.let { date ->
                    anniversaryEpochDay = date.epochDay
                    hasAnniversaryDate = true
                    anniversaryYearly = false
                }
            }
            loading = false
        }
    }

    val category = MemoryCategory.valueOf(categoryName)

    fun performSave() {
        error = null
        if (content.isBlank()) {
            error = "内容不能为空"
            return
        }
        val isAnniversary = category == MemoryCategory.ANNIVERSARY
        val date = if (isAnniversary && hasAnniversaryDate) {
            EntryDate.ofEpochDay(anniversaryEpochDay)
        } else {
            null
        }
        val monthDay = if (date != null && anniversaryYearly) {
            date.localDate.monthValue * 100 + date.localDate.dayOfMonth
        } else {
            null
        }
        val anniversaryDate = if (date != null && !anniversaryYearly) date else null

        scope.launch {
            saving = true
            try {
                val now = AbsoluteInstant.of(clock.now(), clock.zone())
                val base = existing
                if (memoryId != null && base == null) {
                    error = "记忆不存在"
                    return@launch
                }
                val memory = Memory(
                    id = base?.id ?: Ulid.newId(),
                    category = category,
                    title = title.trim().takeIf { it.isNotEmpty() },
                    content = content.trim(),
                    anniversaryDate = anniversaryDate,
                    anniversaryMonthDay = monthDay,
                    createdAt = base?.createdAt ?: now,
                    updatedAt = now
                )
                if (base == null) {
                    memoryRepository.create(memory)
                } else {
                    memoryRepository.update(memory)
                }
                onDone()
            } catch (e: IllegalArgumentException) {
                error = e.message ?: "保存失败"
            } finally {
                saving = false
            }
        }
    }

    fun performDelete() {
        val memory = existing ?: return
        scope.launch {
            memoryRepository.delete(memory.id)
            onDone()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (memoryId == null) "新增记忆" else "编辑记忆") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "返回")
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
                Text("分类", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MemoryCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = {
                                categoryName = item.name
                                error = null
                            },
                            label = { Text(item.label()) }
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("标题（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("内容") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                if (category == MemoryCategory.ANNIVERSARY) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("设置纪念日期", modifier = Modifier.weight(1f))
                        Switch(
                            checked = hasAnniversaryDate,
                            onCheckedChange = { hasAnniversaryDate = it }
                        )
                    }
                    if (hasAnniversaryDate) {
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val date = EntryDate.ofEpochDay(anniversaryEpochDay).localDate
                            Text(
                                if (anniversaryYearly) {
                                    "每年 " + date.format(ANNUAL_FORMAT)
                                } else {
                                    date.format(FULL_DATE_FORMAT)
                                }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("每年循环")
                                Text(
                                    text = if (anniversaryYearly) {
                                        "只记月-日，每年重复"
                                    } else {
                                        "记录完整日期，仅特定一年"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = anniversaryYearly,
                                onCheckedChange = { anniversaryYearly = it }
                            )
                        }
                    }
                }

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
                        onClick = { performSave() },
                        enabled = !saving,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (saving) "保存中" else "保存")
                    }
                }

                if (existing != null) {
                    OutlinedButton(
                        onClick = { performDelete() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("删除这条记忆", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = anniversaryEpochDay * MILLIS_PER_DAY
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            anniversaryEpochDay = Math.floorDiv(millis, MILLIS_PER_DAY)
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
}