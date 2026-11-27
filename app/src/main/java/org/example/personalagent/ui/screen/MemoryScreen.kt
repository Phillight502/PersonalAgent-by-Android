package org.example.personalagent.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.example.personalagent.domain.model.Memory
import org.example.personalagent.domain.model.MemoryCategory
import org.example.personalagent.domain.model.label
import org.example.personalagent.domain.repository.MemoryRepository
import org.example.personalagent.ui.theme.WeekCardPalette
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val ALL_CATEGORIES = "ALL"
private val ANNIVERSARY_FULL_FORMAT = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)

@Composable
fun MemoryScreen(
    memoryRepository: MemoryRepository,
    onOpenEditor: (String?) -> Unit
) {
    val memories by memoryRepository.observeAll().collectAsState(initial = emptyList())
    var selectedCategoryName by rememberSaveable { mutableStateOf(ALL_CATEGORIES) }
    val scope = rememberCoroutineScope()
    val tabs = listOf(ALL_CATEGORIES to "全部") +
        MemoryCategory.entries.map { it.name to it.label() }
    val selectedIndex = tabs.indexOfFirst { it.first == selectedCategoryName }.coerceAtLeast(0)
    val visible = if (selectedCategoryName == ALL_CATEGORIES) {
        memories
    } else {
        memories.filter { it.category.name == selectedCategoryName }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Text(
                text = "记忆",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
            )
            ScrollableTabRow(
                selectedTabIndex = selectedIndex,
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.background,
                divider = {}
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = index == selectedIndex,
                        onClick = { selectedCategoryName = tab.first },
                        text = { Text(tab.second) }
                    )
                }
            }
            if (visible.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (selectedCategoryName == ALL_CATEGORIES) {
                            "还没有记忆"
                        } else {
                            "这个分类还没有记忆"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                        .padding(top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(visible, key = { _, memory -> memory.id }) { index, memory ->
                        MemoryCard(
                            memory = memory,
                            color = WeekCardPalette[index % WeekCardPalette.size],
                            onOpen = { onOpenEditor(memory.id) },
                            onDelete = {
                                scope.launch { memoryRepository.delete(memory.id) }
                            }
                        )
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { onOpenEditor(null) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = "新增记忆")
        }
    }
}

@Composable
private fun MemoryCard(
    memory: Memory,
    color: Color,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = color),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                memory.title?.takeIf { it.isNotBlank() }?.let { title ->
                    Text(text = title, style = MaterialTheme.typography.titleMedium)
                }
                Text(text = memory.content, style = MaterialTheme.typography.bodyMedium)
                anniversaryText(memory)?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = memory.category.label(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "删除记忆",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun anniversaryText(memory: Memory): String? {
    if (memory.category != MemoryCategory.ANNIVERSARY) return null
    memory.anniversaryMonthDay?.let { value ->
        return "纪念日：${value / 100}月${value % 100}日（每年）"
    }
    memory.anniversaryDate?.let { date ->
        return "纪念日：" + date.localDate.format(ANNIVERSARY_FULL_FORMAT)
    }
    return null
}