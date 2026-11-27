package org.example.personalagent.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.example.personalagent.domain.chat.ConversationController
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.provider.ProviderProfile
import org.example.personalagent.domain.provider.ProviderProfileRepository
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.ui.theme.DeleteRed
import org.example.personalagent.ui.theme.Ink
import org.example.personalagent.ui.theme.Muted

private enum class SettingsPage {
    HOME,
    MODEL_SERVICE,
    CHAT_CONFIRM,
    SCHEDULE_PREFERENCE,
    NOTIFICATIONS,
    GENERAL,
    DEBUG
}

@Composable
fun SettingsScreen(
    providerProfileRepository: ProviderProfileRepository,
    settingsRepository: SettingsRepository,
    conversationController: ConversationController,
    onSendTestNotification: () -> Unit,
    onRemindersEnabledChange: (Boolean) -> Unit,
    onStatusBarEnabledChange: (Boolean) -> Unit
) {
    var pageName by rememberSaveable { mutableStateOf(SettingsPage.HOME.name) }
    val page = SettingsPage.valueOf(pageName)
    val settings by settingsRepository.settings.collectAsState(initial = Settings.defaults())
    val profiles by providerProfileRepository.observeAll().collectAsState(initial = emptyList())
    val systemStatus = rememberSettingsSystemStatus()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        when (page) {
            SettingsPage.HOME -> SettingsHomePage(
                settings = settings,
                profiles = profiles,
                systemStatus = systemStatus,
                onOpenModelService = { pageName = SettingsPage.MODEL_SERVICE.name },
                onOpenChatConfirm = { pageName = SettingsPage.CHAT_CONFIRM.name },
                onOpenSchedulePreference = { pageName = SettingsPage.SCHEDULE_PREFERENCE.name },
                onOpenNotifications = { pageName = SettingsPage.NOTIFICATIONS.name },
                onOpenGeneral = { pageName = SettingsPage.GENERAL.name },
                onOpenDebug = { pageName = SettingsPage.DEBUG.name }
            )
            SettingsPage.MODEL_SERVICE -> ModelServicePage(
                repository = providerProfileRepository,
                settingsRepository = settingsRepository,
                onBack = { pageName = SettingsPage.HOME.name }
            )
            SettingsPage.CHAT_CONFIRM -> ChatConfirmPage(
                settingsRepository = settingsRepository,
                onBack = { pageName = SettingsPage.HOME.name }
            )
            SettingsPage.SCHEDULE_PREFERENCE -> SchedulePreferencePage(
                settingsRepository = settingsRepository,
                onBack = { pageName = SettingsPage.HOME.name }
            )
            SettingsPage.NOTIFICATIONS -> NotificationSettingsPage(
                settingsRepository = settingsRepository,
                onRemindersEnabledChange = onRemindersEnabledChange,
                onStatusBarEnabledChange = onStatusBarEnabledChange,
                onBack = { pageName = SettingsPage.HOME.name }
            )
            SettingsPage.GENERAL -> GeneralPage(
                onBack = { pageName = SettingsPage.HOME.name }
            )
            SettingsPage.DEBUG -> DebugPage(
                conversationController = conversationController,
                onSendTestNotification = onSendTestNotification,
                onBack = { pageName = SettingsPage.HOME.name }
            )
        }
    }
}

@Composable
private fun SettingsHomePage(
    settings: Settings,
    profiles: List<ProviderProfile>,
    systemStatus: SettingsSystemStatus,
    onOpenModelService: () -> Unit,
    onOpenChatConfirm: () -> Unit,
    onOpenSchedulePreference: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenDebug: () -> Unit
) {
    var versionTapCount by rememberSaveable { mutableStateOf(0) }
    var lastVersionTapAt by rememberSaveable { mutableStateOf(0L) }
    val currentProfile = profiles.firstOrNull { it.isCurrent }
    val modelSubtitle = currentProfile?.let { "${it.name} · ${it.textModel}" }
        ?: "尚未配置模型服务"
    val confirmSubtitle = if (settings.confirmCreate || settings.confirmModifyCancel) {
        "创建/修改前按开关确认"
    } else {
        "已关闭写操作确认，删除仍需二次确认"
    }
    val bufferSubtitle = if (settings.bufferMinutes == 0) {
        "不设置冲突缓冲"
    } else {
        "冲突缓冲 ${settings.bufferMinutes} 分钟"
    }
    val reminderSubtitle = when {
        !settings.remindersEnabled -> "提醒总开关已关闭"
        !systemStatus.notificationsEnabled -> "通知权限未开启，提醒无法显示"
        !systemStatus.batteryWhitelisted -> "通知已开启，建议加入电池白名单"
        else -> "通知与后台保障已就绪"
    }
    val reminderColor = if (settings.remindersEnabled && !systemStatus.notificationsEnabled) {
        DeleteRed
    } else {
        Muted
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)) {
                Text(
                    text = "设置",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Ink
                )
                Text(
                    text = "日程小助理 · 本机运行，无云端账号",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted
                )
            }
        }
        item { SettingsGroupTitle("AI 与对话") }
        item {
            SettingsNavRow(
                title = "模型服务",
                subtitle = modelSubtitle,
                onClick = onOpenModelService
            )
        }
        item {
            SettingsNavRow(
                title = "对话与确认",
                subtitle = confirmSubtitle,
                onClick = onOpenChatConfirm
            )
        }
        item { SettingsGroupTitle("日程与提醒") }
        item {
            SettingsNavRow(
                title = "日程偏好",
                subtitle = bufferSubtitle,
                onClick = onOpenSchedulePreference
            )
        }
        item {
            SettingsNavRow(
                title = "提醒与通知",
                subtitle = reminderSubtitle,
                subtitleColor = reminderColor,
                onClick = onOpenNotifications
            )
        }
        item { SettingsGroupTitle("数据与通用") }
        item {
            SettingsNavRow(
                title = "通用与数据",
                subtitle = "语音播报、备份与导出",
                onClick = onOpenGeneral
            )
        }
        item { SettingsGroupTitle("关于") }
        item {
            WarmOutlinedCard(
                onClick = {
                    val now = System.currentTimeMillis()
                    versionTapCount =
                        if (now - lastVersionTapAt <= 1500L) versionTapCount + 1 else 1
                    lastVersionTapAt = now
                    if (versionTapCount >= 7) {
                        versionTapCount = 0
                        onOpenDebug()
                    }
                }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "PersonalAgent",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Ink
                    )
                    Text(
                        text = "日程小助理 v1.0",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted
                    )
                }
            }
        }
        item { Spacer(Modifier.padding(bottom = 24.dp)) }
    }
}