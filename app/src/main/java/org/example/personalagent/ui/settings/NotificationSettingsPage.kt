package org.example.personalagent.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.platform.settings.SystemSettingsLauncher
import org.example.personalagent.ui.theme.DeleteRed
import org.example.personalagent.ui.theme.Muted

@Composable
fun NotificationSettingsPage(
    settingsRepository: SettingsRepository,
    onRemindersEnabledChange: (Boolean) -> Unit,
    onStatusBarEnabledChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val settings by settingsRepository.settings
        .collectAsState(initial = Settings.defaults())
    val systemStatus = rememberSettingsSystemStatus()
    val context = LocalContext.current
    val showExactAlarmGuide = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SubPageHeader(
                title = "提醒与通知",
                subtitle = "提醒、常驻状态与后台运行保障。",
                onBack = onBack
            )
        }
        item { SettingsGroupTitle("提醒") }
        item {
            SettingsSwitchRow(
                title = "提醒总开关",
                subtitle = "关闭后立即撤销全部已排提醒，重新打开按当前数据恢复。",
                checked = settings.remindersEnabled,
                onCheckedChange = onRemindersEnabledChange
            )
        }
        item {
            SettingsSwitchRow(
                title = "常驻状态栏",
                subtitle = "静默显示进行中、下一项与今日安排；刷新不响铃、不震动。",
                checked = settings.statusBarEnabled,
                onCheckedChange = onStatusBarEnabledChange
            )
        }
        item { SettingsGroupTitle("通知保障") }
        item {
            SettingsGuideCard(
                title = "通知权限",
                description = if (systemStatus.notificationsEnabled) {
                    "已开启，提醒与常驻状态可以正常显示。"
                } else {
                    "未开启时提醒不会显示；提醒数据不会丢失，授权后按当前数据恢复。"
                },
                statusLabel = if (systemStatus.notificationsEnabled) "已开启" else "未开启",
                tone = if (systemStatus.notificationsEnabled) {
                    SettingsStatusTone.OK
                } else {
                    SettingsStatusTone.WARNING
                },
                actionLabel = if (systemStatus.notificationsEnabled) null else "去开启",
                onAction = { SystemSettingsLauncher.openNotificationSettings(context) }
            )
        }
        item {
            SettingsGuideCard(
                title = "电池优化白名单",
                description = if (systemStatus.batteryWhitelisted) {
                    "已加入白名单，系统不会因省电策略限制小助手的后台提醒。"
                } else {
                    "未加入白名单时，系统省电策略可能延迟或拦截后台上报的提醒。"
                },
                statusLabel = if (systemStatus.batteryWhitelisted) "已加入" else "未加入",
                tone = if (systemStatus.batteryWhitelisted) {
                    SettingsStatusTone.OK
                } else {
                    SettingsStatusTone.NEUTRAL
                },
                actionLabel = if (systemStatus.batteryWhitelisted) null else "加入白名单",
                onAction = {
                    SystemSettingsLauncher.requestIgnoreBatteryOptimizations(context)
                }
            )
        }
        systemStatus.autoStartGuide?.let { guide ->
            item {
                SettingsGuideCard(
                    title = "允许自启动（${guide.manufacturerLabel}）",
                    description = "请在系统自启动管理中允许小助手自启动，避免进程被回收后漏提醒。",
                    statusLabel = "建议开启",
                    tone = SettingsStatusTone.NEUTRAL,
                    actionLabel = "去设置",
                    onAction = { SystemSettingsLauncher.openAutoStartSettings(context) }
                )
            }
        }
        if (showExactAlarmGuide) {
            item {
                SettingsGuideCard(
                    title = "精确提醒",
                    description = if (systemStatus.exactAlarmsAllowed) {
                        "已授权精确闹钟，提醒可按设定时刻准时触发。"
                    } else {
                        "未授权时提醒可能被系统延后；授权后按设定时刻准时触达。"
                    },
                    statusLabel = if (systemStatus.exactAlarmsAllowed) "已授权" else "未授权",
                    tone = if (systemStatus.exactAlarmsAllowed) {
                        SettingsStatusTone.OK
                    } else {
                        SettingsStatusTone.NEUTRAL
                    },
                    actionLabel = if (systemStatus.exactAlarmsAllowed) null else "去授权",
                    onAction = { SystemSettingsLauncher.requestExactAlarms(context) }
                )
            }
        }
        item {
            Text(
                text = "以上授权均不影响条目与对话数据；未授权期间仍可正常使用全部功能。",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        if (!systemStatus.notificationsEnabled) {
            item {
                Text(
                    text = "提醒可能不生效：授予通知权限后，已保存的提醒会自动恢复。",
                    style = MaterialTheme.typography.bodySmall,
                    color = DeleteRed,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
        }
    }
}