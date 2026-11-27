package org.example.personalagent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.launch
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.provider.ModelConnectionResult
import org.example.personalagent.domain.provider.ProviderPresets
import org.example.personalagent.domain.provider.ProviderProfile
import org.example.personalagent.domain.provider.ProviderProfileRepository
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.ui.theme.DeleteRed
import org.example.personalagent.ui.theme.Ink
import org.example.personalagent.ui.theme.Muted

@Composable
fun ModelServicePage(
    repository: ProviderProfileRepository,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit
) {
    val profiles by repository.observeAll().collectAsState(initial = emptyList())
    val settings by settingsRepository.settings.collectAsState(initial = Settings.defaults())
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ProviderProfile?>(null) }
    var testResult by remember { mutableStateOf<ModelConnectionResult?>(null) }
    var testingId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    if (editorOpen) {
        ProviderProfileEditorScreen(
            existingId = editingId.takeIf { it.isNotEmpty() },
            repository = repository,
            onDone = {
                editorOpen = false
                editingId = ""
            },
            onCancel = {
                editorOpen = false
                editingId = ""
            }
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SubPageHeader(
                title = "模型服务",
                subtitle = "仅支持 OpenAI 兼容的 HTTPS 接口；密钥只保存在本机。",
                onBack = onBack
            )
        }
        item { SettingsGroupTitle("服务偏好") }
        item {
            SettingsSwitchRow(
                title = "深度思考",
                subtitle = "开启后对 DeepSeek / 智谱 GLM 发送思考模式参数；自定义服务不发送",
                checked = settings.deepThinkingEnabled,
                onCheckedChange = { value ->
                    scope.launch {
                        settingsRepository.update(settings.copy(deepThinkingEnabled = value))
                    }
                }
            )
        }
        item { SettingsGroupTitle("服务列表") }
        item {
            Button(
                onClick = {
                    editingId = ""
                    editorOpen = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("新增模型服务")
            }
        }
        if (profiles.isEmpty()) {
            item {
                Text(
                    text = "尚未配置模型服务",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted
                )
            }
        }
        items(profiles, key = { it.id }) { profile ->
            ProviderProfileCard(
                profile = profile,
                testing = testingId == profile.id,
                onSetCurrent = {
                    scope.launch { repository.setCurrent(profile.id) }
                },
                onTest = {
                    scope.launch {
                        testingId = profile.id
                        testResult = repository.testConnection(profile.id)
                        testingId = null
                    }
                },
                onEdit = {
                    editingId = profile.id
                    editorOpen = true
                },
                onDelete = { pendingDelete = profile }
            )
        }
        item {
            SettingsPageNote("未配置服务时对话与图片理解不可用；条目管理仍可正常使用。")
        }
        item { Spacer(Modifier.padding(bottom = 24.dp)) }
    }

    testResult?.let { result ->
        AlertDialog(
            onDismissRequest = { testResult = null },
            title = { Text(if (result.success) "连接成功" else "连接失败") },
            text = { Text(result.message) },
            confirmButton = {
                TextButton(onClick = { testResult = null }) { Text("确定") }
            }
        )
    }

    pendingDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除模型服务") },
            text = { Text("确定删除「${profile.name}」吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        scope.launch { repository.delete(profile.id) }
                    }
                ) { Text("删除", color = DeleteRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ProviderProfileCard(
    profile: ProviderProfile,
    testing: Boolean,
    onSetCurrent: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    WarmOutlinedCard {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink,
                    modifier = Modifier.weight(1f)
                )
                if (profile.isCurrent) {
                    Text(
                        text = "当前",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = "预设：${ProviderPresets.byKey(profile.presetKey).label}",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            Text(
                text = profile.baseUrl,
                style = MaterialTheme.typography.bodySmall,
                color = Ink
            )
            Text(
                text = "文本：${profile.textModel}" +
                    (profile.imageModel?.let { "；图片：$it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = Ink
            )
            Text(
                text = if (profile.hasApiKey) "API Key：已配置" else "API Key：未配置",
                style = MaterialTheme.typography.bodySmall,
                color = Muted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!profile.isCurrent) {
                    TextButton(onClick = onSetCurrent) { Text("设为当前") }
                }
                TextButton(onClick = onTest, enabled = !testing) {
                    Text(if (testing) "测试中" else "测试连接")
                }
                TextButton(onClick = onEdit) { Text("编辑") }
                TextButton(onClick = onDelete) { Text("删除", color = DeleteRed) }
            }
        }
    }
}