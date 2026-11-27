package org.example.personalagent.ui.conversation

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import org.example.personalagent.domain.chat.ConversationController
import org.example.personalagent.domain.chat.FrozenDraftCard
import org.example.personalagent.domain.model.Message
import org.example.personalagent.platform.attachment.ImageAttachmentStore
import org.example.personalagent.platform.attachment.StoredImage
import org.example.personalagent.platform.clock.ClockProvider
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    controller: ConversationController,
    onOpenSettings: () -> Unit,
    clock: ClockProvider,
    modifier: Modifier = Modifier
) {
    val state by controller.state.collectAsState()
    val listState = rememberLazyListState()
    var input by rememberSaveable { mutableStateOf("") }
    var pendingDeleteMessageId by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingImage by remember { mutableStateOf<StoredImage?>(null) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var cameraFile by remember { mutableStateOf<File?>(null) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val stored = ImageAttachmentStore.importFromUri(context, uri)
                if (stored == null) {
                    Toast.makeText(context, "图片读取失败，请换一张图片", Toast.LENGTH_SHORT).show()
                } else {
                    ImageAttachmentStore.delete(pendingImage?.path)
                    pendingImage = stored
                }
            }
        }
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = cameraFile
        cameraFile = null
        if (file != null && success) {
            scope.launch {
                val stored = ImageAttachmentStore.importFromFile(context, file)
                if (stored == null) {
                    Toast.makeText(context, "照片读取失败，请重试", Toast.LENGTH_SHORT).show()
                } else {
                    ImageAttachmentStore.delete(pendingImage?.path)
                    pendingImage = stored
                }
            }
        } else {
            file?.delete()
        }
    }
    val launchCamera: () -> Unit = {
        val file = ImageAttachmentStore.newCameraFile(context)
        cameraFile = file
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        takePicture.launch(uri)
    }

    DisposableEffect(Unit) {
        onDispose {
            ImageAttachmentStore.delete(pendingImage?.path)
        }
    }

    val zone = clock.zone()
    val today = clock.today()
    val avatarRes = assistantAvatarRes(
        presetKey = state.currentPresetKey,
        textModel = state.currentTextModel
    )

    val showEmpty = state.messages.isEmpty() &&
        state.drafts.isEmpty() &&
        state.frozenDraftCards.isEmpty()
    val showPrompts = !showEmpty && state.drafts.isEmpty() && !state.sending && input.isBlank()
    val showThinking = state.sending
    val timeline = remember(state.messages, state.frozenDraftCards, zone) {
        buildTimeline(state.messages, state.frozenDraftCards, zone)
    }
    val itemCount = timeline.size +
        (if (state.drafts.isNotEmpty()) 1 else 0) +
        (if (showThinking) 1 else 0) +
        (if (state.transientError != null) 1 else 0)

    LaunchedEffect(itemCount) {
        if (itemCount > 0) {
            listState.animateScrollToItem(itemCount - 1)
        }
    }

    val pickPrompt: (String) -> Unit = { prompt ->
        input = prompt
        focusRequester.requestFocus()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()

    ) {
        ConversationHeader(today = today, avatarRes = avatarRes)
        state.configurationIssue?.let { issue ->
            ConfigurationBar(issue = issue, onOpenSettings = onOpenSettings)
        }
        if (showEmpty) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                EmptyConversation(onPickPrompt = pickPrompt, avatarRes = avatarRes)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    horizontal = ConversationTokens.HorizontalPadding,
                    vertical = 8.dp
                )
            ) {
                items(
                    items = timeline,
                    key = { it.key }
                ) { item ->
                    when (item) {
                        is ConversationItem.MessageItem -> Column {
                            if (item.showDateDivider) {
                                DateDivider(item.date)
                            }
                            MessageBubble(
                                message = item.message,
                                zone = zone,
                                avatarRes = avatarRes,
                                topSpacing = item.topSpacing,
                                onLongPress = { pendingDeleteMessageId = item.message.id }
                            )
                        }
                        is ConversationItem.FrozenCardItem -> DraftPanel(
                            drafts = item.card.drafts,
                            selectedIds = item.card.selectedIds,
                            onToggle = {},
                            onConfirm = {},
                            onDiscard = {},
                            locked = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        )
                    }
                }

                if (state.drafts.isNotEmpty()) {
                    item {
                        DraftPanel(
                            drafts = state.drafts,
                            selectedIds = state.selectedDraftIds,
                            onToggle = controller::toggleDraft,
                            onConfirm = controller::confirmSelected,
                            onDiscard = controller::discardAll,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        )
                    }
                }
                if (showThinking) {
                    item {
                        ThinkingIndicator(
                            avatarRes = avatarRes,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                state.transientError?.let { error ->
                    item {
                        ErrorBanner(
                            message = error,
                            onRetry = if (state.canRetry) {
                                controller::retryLastRequest
                            } else {
                                null
                            },
                            onDismiss = controller::clearTransientError
                        )
                    }
                }
            }
        }
        if (showPrompts) {
            QuickPrompts(
                onPick = pickPrompt,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
        pendingImage?.let { image ->
            AttachmentPreview(
                image = image,
                onRemove = {
                    ImageAttachmentStore.delete(image.path)
                    pendingImage = null
                }
            )
        }
        Composer(
            value = input,
            onValueChange = { input = it },
            enabled = !state.sending && state.drafts.isEmpty(),
            sending = state.sending,
            hasAttachment = pendingImage != null,
            onStop = controller::stopGenerating,
            focusRequester = focusRequester,
            onPickAttachment = { showAttachmentSheet = true },
            onSend = {
                val image = pendingImage
                val started = controller.send(input, image?.path, image?.name)
                if (started) {
                    input = ""
                    pendingImage = null
                }
                focusRequester.requestFocus()
            }
        )
    }

    if (showAttachmentSheet) {
        ModalBottomSheet(onDismissRequest = { showAttachmentSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ConversationTokens.HorizontalPadding, vertical = 8.dp)
            ) {
                Text("添加图片", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        showAttachmentSheet = false
                        launchCamera()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("拍照")
                }
                TextButton(
                    onClick = {
                        showAttachmentSheet = false
                        pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("从相册选择")
                }
                Text(
                    text = "图片会发送至当前配置的模型服务用于识别。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }

    pendingDeleteMessageId?.let { messageId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMessageId = null },
            title = { Text("删除这条消息") },
            text = { Text("删除后不可恢复，确定吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.deleteMessage(messageId)
                        pendingDeleteMessageId = null
                    }
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMessageId = null }) { Text("取消") }
            }
        )
    }
}

private sealed interface ConversationItem {
    val key: String

    data class MessageItem(
        val message: Message,
        val date: LocalDate,
        val showDateDivider: Boolean,
        val topSpacing: Dp
    ) : ConversationItem {
        override val key: String
            get() = message.id
    }

    data class FrozenCardItem(val card: FrozenDraftCard) : ConversationItem {
        override val key: String
            get() = "frozen-${card.id}"
    }
}

private fun buildTimeline(
    messages: List<Message>,
    frozenCards: List<FrozenDraftCard>,
    zone: ZoneId
): List<ConversationItem> = buildList {
    val cardsByAnchor = frozenCards.groupBy { it.anchorIndex }
    messages.forEachIndexed { index, message ->
        cardsByAnchor[index]?.forEach { card ->
            add(ConversationItem.FrozenCardItem(card))
        }
        val date = message.createdAt.toLocalDateTime(zone).toLocalDate()
        val previous = messages.getOrNull(index - 1)
        val previousDate = previous?.createdAt?.toLocalDateTime(zone)?.toLocalDate()
        add(
            ConversationItem.MessageItem(
                message = message,
                date = date,
                showDateDivider = previousDate == null || previousDate != date,
                topSpacing = when {
                    previous == null -> 2.dp
                    previous.role != message.role -> 12.dp
                    else -> 4.dp
                }
            )
        )
    }
    cardsByAnchor.entries
        .filter { it.key >= messages.size }
        .sortedBy { it.key }
        .forEach { entry ->
            entry.value.forEach { card ->
                add(ConversationItem.FrozenCardItem(card))
            }
        }
}

@Composable
private fun ConfigurationBar(
    issue: String,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = ConversationTokens.HorizontalPadding,
                vertical = 4.dp
            )
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = issue,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        TextButton(
            onClick = onOpenSettings,
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Text("去设置")
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Text("重试")
                }
            }
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Text("知道了")
            }
        }
    }
}