package org.example.personalagent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.ui.theme.Ink
import org.example.personalagent.ui.theme.Muted

@Composable
fun SchedulePreferencePage(
    settingsRepository: SettingsRepository,
    onBack: () -> Unit
) {
    val settings by settingsRepository.settings
        .collectAsState(initial = Settings.defaults())
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SubPageHeader(
                title = "日程偏好",
                subtitle = "冲突提示中相邻日程的缓冲时间。",
                onBack = onBack
            )
        }
        item { SettingsGroupTitle("冲突提示") }
        item {
            WarmOutlinedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "冲突缓冲时间",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Ink
                    )
                    Text(
                        text = "两条日程的间隔小于该时间时，视为时间冲突。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted
                    )
                    BufferOptionChips(
                        selectedMinutes = settings.bufferMinutes,
                        onSelect = { minutes ->
                            scope.launch {
                                settingsRepository.update(
                                    settings.copy(bufferMinutes = minutes)
                                )
                            }
                        }
                    )
                }
            }
        }
        item { SettingsPageNote("缓冲时间只用于冲突判断，不改变任何日程的实际时间。") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BufferOptionChips(
    selectedMinutes: Int,
    onSelect: (Int) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Settings.BUFFER_OPTIONS.sorted().forEach { minutes ->
            FilterChip(
                selected = selectedMinutes == minutes,
                onClick = { onSelect(minutes) },
                label = {
                    Text(
                        text = if (minutes == 0) "不缓冲" else "$minutes 分钟",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            )
        }
    }
}