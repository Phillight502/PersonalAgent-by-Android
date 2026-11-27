package org.example.personalagent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.repository.SettingsRepository

@Composable
fun ChatConfirmPage(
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
                title = "对话与确认",
                subtitle = "控制 AI 操作前是否需要你确认；关闭后直接执行。",
                onBack = onBack
            )
        }
        item { SettingsGroupTitle("写操作确认") }
        item {
            SettingsSwitchRow(
                title = "创建前确认",
                subtitle = "AI 新增条目或记忆时，先弹卡片确认",
                checked = settings.confirmCreate,
                onCheckedChange = { value ->
                    scope.launch {
                        settingsRepository.update(settings.copy(confirmCreate = value))
                    }
                }
            )
        }
        item {
            SettingsSwitchRow(
                title = "修改/取消前确认",
                subtitle = "AI 修改或取消条目前，先弹卡片确认",
                checked = settings.confirmModifyCancel,
                onCheckedChange = { value ->
                    scope.launch {
                        settingsRepository.update(
                            settings.copy(confirmModifyCancel = value)
                        )
                    }
                }
            )
        }
        item { SettingsPageNote("删除操作始终需要确认，不受开关影响。") }
    }
}