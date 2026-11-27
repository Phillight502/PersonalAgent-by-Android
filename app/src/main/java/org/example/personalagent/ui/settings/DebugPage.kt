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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import org.example.personalagent.domain.chat.ChatDebugLog
import org.example.personalagent.domain.chat.ConversationController
import org.example.personalagent.domain.chat.DebugFinishKind
import org.example.personalagent.domain.model.MessageRole
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DebugPage(
    conversationController: ConversationController,
    onSendTestNotification: () -> Unit,
    onBack: () -> Unit
) {
    val state by conversationController.state.collectAsState()
    val debugLogs by conversationController.debugLogs.collectAsState()
    val testResults by conversationController.testResults.collectAsState()
    var expandedLogId by rememberSaveable { mutableStateOf<String?>(null) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var showClearScheduleDialog by rememberSaveable { mutableStateOf(false) }
    val timeFormat = rememberSaveable { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val notificationsEnabled = remember {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SubPageHeader(
                title = "开发者调试",
                subtitle = "开发调试入口；数据仅保存在内存，重启清空。",
                onBack = onBack
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "调试环境",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showClearDialog = true }) {
                    Text("清空对话")
                }
                TextButton(onClick = { showClearScheduleDialog = true }) {
                    Text("清空日程数据")
                }
                TextButton(onClick = onSendTestNotification) {
                    Text("测试通知")
                }
            }
        }

        item {
            Text(
                text = if (notificationsEnabled) {
                    "通知权限：已开启"
                } else {
                    "通知权限：未开启，测试通知不会显示"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (notificationsEnabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                },
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "本次待测试项（${testResults.count { it.value }} 通过 / ${testResults.count { !it.value }} 失败 / ${PendingTests.size} 条）",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(buildTestResultMarkdown(testResults)))
                }) {
                    Text("导出结果")
                }
            }
        }
        items(PendingTests, key = { it.id }) { test ->
            PendingTestCard(
                test = test,
                status = testResults[test.id],
                onPass = { conversationController.setTestResult(test.id, true) },
                onFail = { conversationController.setTestResult(test.id, false) },
                onClear = { conversationController.clearTestResult(test.id) }
            )
        }

        item {
            Text(
                text = "AI-用户交流记录（${state.messages.size} 条）",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        items(state.messages, key = { it.id }) { message ->
            WarmOutlinedCard {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = if (message.role == MessageRole.USER) "用户" else "AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.role == MessageRole.USER) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = message.text.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI 请求记录（${debugLogs.size} 条，最多保留 50 条）",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(buildDebugExport(debugLogs.takeLast(10), timeFormat)))
                }) {
                    Text("导出最近 10 条")
                }
            }
        }
        if (debugLogs.isEmpty()) {
            item {
                Text(
                    text = "暂无请求记录；发送一句话后回来查看。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(debugLogs, key = { it.id }) { log ->
            DebugLogCard(
                log = log,
                timeText = timeFormat.format(Date(log.timestampMillis)),
                expanded = expandedLogId == log.id,
                onToggle = {
                    expandedLogId = if (expandedLogId == log.id) null else log.id
                },
                onCopy = {
                    clipboard.setText(AnnotatedString(buildDebugExport(listOf(log), timeFormat)))
                }
            )
        }
        item { Spacer(Modifier.padding(bottom = 24.dp)) }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清空全部对话") },
            text = { Text("将删除所有对话消息，不可恢复，确定吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        conversationController.clearMessages()
                        showClearDialog = false
                    }
                ) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消") }
            }
        )
    }
    if (showClearScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showClearScheduleDialog = false },
            title = { Text("清空日程数据") },
            text = { Text("将删除全部日程、待办、计划和心愿（含归档），不可恢复，确定吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        conversationController.clearScheduleData()
                        showClearScheduleDialog = false
                    }
                ) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearScheduleDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun DebugLogCard(
    log: ChatDebugLog,
    timeText: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onCopy: () -> Unit
) {
    val toolSummary = if (log.toolTraces.isEmpty()) {
        "无工具"
    } else {
        log.toolTraces.joinToString("、") { it.name }
    }
    WarmOutlinedCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$timeText · ${log.durationMillis}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "结束方式=${finishLabel(log.finishKind)} · $toolSummary",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (log.finishKind == DebugFinishKind.ERROR) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    log.errorMessage?.let {
                        Text(
                            text = "错误：$it",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                TextButton(onClick = onToggle) {
                    Text(if (expanded) "收起" else "展开")
                }
            }
            if (expanded) {
                val visibleMessages = log.requestMessages.filterNot { message ->
                    message.role == "system" && message.content?.startsWith("[身份]") == true
                }
                val omittedCount = log.requestMessages.size - visibleMessages.size
                SelectionContainer {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "请求（${visibleMessages.size} 条消息）：",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        if (omittedCount > 0) {
                            Text(
                                text = "系统提示词已省略（$omittedCount 条）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        visibleMessages.forEach { chatMessage ->
                            Text(
                                text = "[${chatMessage.role}] ${chatMessage.content}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Text(
                            text = "模型原始返回：",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        Text(
                            text = log.rawResponse ?: "（无响应内容）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(
                            text = "工具轨迹：",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        if (log.toolTraces.isEmpty()) {
                            Text(
                                text = "（无）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        log.toolTraces.forEach { trace ->
                            val flags = buildList {
                                if (trace.deferred) add("弹卡")
                                if (trace.executed) add("已执行")
                            }.joinToString("/")
                            Text(
                                text = buildString {
                                    append("- ${trace.name} ${trace.arguments}")
                                    if (flags.isNotEmpty()) append(" [$flags]")
                                    appendLine()
                                    append("  结果：${trace.result}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        TextButton(onClick = onCopy) {
                            Text("复制本条")
                        }
                    }
                }
            }
        }
    }
}

private data class PendingTest(
    val id: String,
    val title: String,
    val steps: String,
    val input: String
)

private val PendingTests = listOf(
    PendingTest(
        id = "T1",
        title = "长会话连续写操作",
        steps = "不清空对话，依次：改时间 → 清地点 → 删除",
        input = "把团队会议改到下午四点 / 把团队会议的地点删掉 / 删掉团队会议"
    ),
    PendingTest(
        id = "T2",
        title = "穿插闲聊后写操作仍弹卡",
        steps = "先闲聊两句，再发写操作",
        input = "你好 / 今天忙吗 → 记一下明天交材料"
    ),
    PendingTest(
        id = "T3",
        title = "模糊指代先列候选",
        steps = "库中同时有「团队会议」「周会」",
        input = "会议不开了"
    ),
    PendingTest(
        id = "T4",
        title = "重启后历史与轨迹保持",
        steps = "杀掉应用重开，观察历史与写操作",
        input = "把团队会议改到下午四点"
    ),
    PendingTest(
        id = "T5",
        title = "拒绝后再次明确要求可创建",
        steps = "先拒绝一次体检卡，再明确要求",
        input = "帮我建一个明天上午10点的体检提醒"
    ),
    PendingTest(
        id = "T6",
        title = "无时刻待办追问",
        steps = "执行创建卡片后应追问一次时间",
        input = "记一下要交材料"
    ),
    PendingTest(
        id = "T7",
        title = "导出最近 10 条不截断",
        steps = "点「导出最近 10 条」后粘贴验证",
        input = "（无需输入）"
    )
)

@Composable
private fun PendingTestCard(
    test: PendingTest,
    status: Boolean?,
    onPass: () -> Unit,
    onFail: () -> Unit,
    onClear: () -> Unit
) {
    WarmOutlinedCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${test.id} ${test.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TestStatusBadge(status)
            }
            Text(
                text = "步骤：${test.steps}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = "输入：${test.input}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onPass) { Text("通过") }
                TextButton(onClick = onFail) { Text("失败") }
                TextButton(onClick = onClear) { Text("清除") }
            }
        }
    }
}

@Composable
private fun TestStatusBadge(status: Boolean?) {
    val label = when (status) {
        true -> "通过"
        false -> "失败"
        null -> "未测"
    }
    val color = when (status) {
        true -> MaterialTheme.colorScheme.primary
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color
    )
}

private fun finishLabel(kind: String): String = when (kind) {
    DebugFinishKind.REPLY -> "文本回复"
    DebugFinishKind.TOOLS -> "继续工具轮"
    DebugFinishKind.DEFER -> "待确认弹卡"
    DebugFinishKind.GUARD -> "意图守卫纠偏"
    DebugFinishKind.GUARD_FAIL -> "守卫终检失败"
    DebugFinishKind.CLAIM_CORRECTED -> "claim 纠偏"
    DebugFinishKind.MIXED_SUBMIT -> "混排纠偏"
    DebugFinishKind.EMPTY_SUBMIT -> "空回复纠偏"
    DebugFinishKind.EMPTY_RETRY -> "空响应重试"
    DebugFinishKind.EMPTY_FAIL -> "空响应失败"
    DebugFinishKind.MAX_ROUNDS -> "轮次超限"
    DebugFinishKind.INTERRUPTED -> "中断"
    DebugFinishKind.ERROR -> "请求失败"
    else -> kind.ifBlank { "未知" }
}

private fun buildTestResultMarkdown(results: Map<String, Boolean>): String = buildString {
    appendLine("# 本次待测试项结果（调试页导出）")
    appendLine()
    appendLine("通过：${results.count { it.value }} / 失败：${results.count { !it.value }} / 未测：${PendingTests.count { !results.containsKey(it.id) }}")
    appendLine()
    appendLine("| 用例 | 结果 |")
    appendLine("|---|---|")
    PendingTests.forEach { test ->
        val label = when (results[test.id]) {
            true -> "通过"
            false -> "失败"
            null -> "未测"
        }
        appendLine("| ${test.id} ${test.title} | $label |")
    }
}

private fun buildDebugExport(logs: List<ChatDebugLog>, timeFormat: SimpleDateFormat): String {
    if (logs.isEmpty()) return "（暂无请求记录）"
    return buildString {
        logs.forEach { log ->
            appendLine("=== ${timeFormat.format(Date(log.timestampMillis))} · ${log.durationMillis}ms · ${finishLabel(log.finishKind)} ===")
            appendLine("请求消息：")
            log.requestMessages.forEach { message ->
                val content = message.content.orEmpty()
                when (message.role) {
                    "system" -> appendLine("[system] ${content.take(200)}…")
                    "assistant" -> {
                        appendLine("[assistant] ${content.take(500)}")
                        message.toolCalls.forEach { call ->
                            appendLine("  ↳ ${call.name} ${call.arguments}")
                        }
                    }
                    "tool" -> appendLine("[tool:${message.toolCallId}] ${content.take(500)}")
                    else -> appendLine("[${message.role}] ${content.take(500)}")
                }
            }
            appendLine("模型原始返回：")
            appendLine(log.rawResponse ?: "（无）")
            appendLine("工具轨迹：")
            if (log.toolTraces.isEmpty()) {
                appendLine("（无）")
            }
            log.toolTraces.forEach { trace ->
                val flags = buildList {
                    if (trace.deferred) add("弹卡")
                    if (trace.executed) add("已执行")
                }.joinToString("/")
                appendLine("- ${trace.name} ${trace.arguments}${if (flags.isNotEmpty()) " [$flags]" else ""}")
                appendLine("  结果：${trace.result.take(300)}")
            }
            log.errorMessage?.let { appendLine("错误：$it") }
            appendLine()
        }
    }
}