package org.example.personalagent.domain.chat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.example.personalagent.domain.model.AttachmentKind
import org.example.personalagent.domain.model.AuditActor
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryPriority
import org.example.personalagent.domain.model.EntryScope
import org.example.personalagent.domain.model.EntrySource
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.Memory
import org.example.personalagent.domain.model.MemoryCategory
import org.example.personalagent.domain.model.Message
import org.example.personalagent.domain.model.MessageRole
import org.example.personalagent.domain.model.RejectedFingerprint
import org.example.personalagent.domain.model.Ulid
import org.example.personalagent.domain.model.display
import org.example.personalagent.domain.model.label
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.model.time.RemindBefore
import org.example.personalagent.domain.provider.ChatCredentials
import org.example.personalagent.domain.provider.ModelErrorCategory
import org.example.personalagent.domain.provider.ProviderProfileRepository
import org.example.personalagent.domain.recurrence.RecurrenceExpander
import org.example.personalagent.domain.repository.EntryRepository
import org.example.personalagent.domain.repository.MemoryRepository
import org.example.personalagent.domain.repository.MessageRepository
import org.example.personalagent.domain.repository.RejectedFingerprintRepository
import org.example.personalagent.domain.repository.SettingsRepository
import org.example.personalagent.domain.free.FreeSlotEngine
import org.example.personalagent.domain.review.ReviewEngine
import org.example.personalagent.domain.time.ClarifyReason
import org.example.personalagent.domain.time.TimeParseResult
import org.example.personalagent.domain.time.TimeParser
import org.example.personalagent.platform.clock.ClockProvider
import org.example.personalagent.platform.attachment.ImageAttachmentStore
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class ConversationUiState(
    val messages: List<Message> = emptyList(),
    val drafts: List<PendingDraft> = emptyList(),
    val frozenDraftCards: List<FrozenDraftCard> = emptyList(),
    val selectedDraftIds: Set<String> = emptySet(),
    val sending: Boolean = false,
    val configurationIssue: String? = null,
    val transientError: String? = null,
    val canRetry: Boolean = false,
    val currentPresetKey: String? = null,
    val currentTextModel: String = "",
    val currentImageModel: String = ""
)

class ConversationController(
    private val scope: CoroutineScope,
    private val clock: ClockProvider,
    private val messageRepository: MessageRepository,
    private val entryRepository: EntryRepository,
    private val memoryRepository: MemoryRepository,
    private val providerProfileRepository: ProviderProfileRepository,
    private val settingsRepository: SettingsRepository,
    private val rejectedFingerprintRepository: RejectedFingerprintRepository,
    private val modelGateway: ChatModelGateway,
    private val promptBuilder: ChatPromptBuilder = ChatPromptBuilder(clock),
    private val queryService: QueryService = QueryService(clock),
    private val draftExecutor: DraftExecutor = DraftExecutor(entryRepository, memoryRepository)
) {
    private val _state = MutableStateFlow(ConversationUiState())
    val state: StateFlow<ConversationUiState> = _state.asStateFlow()

    private val _debugLogs = MutableStateFlow<List<ChatDebugLog>>(emptyList())
    val debugLogs: StateFlow<List<ChatDebugLog>> = _debugLogs.asStateFlow()

    private val _testResults = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val testResults: StateFlow<Map<String, Boolean>> = _testResults.asStateFlow()

    private var streamingJob: Job? = null
    private var pendingRound: PendingRound? = null
    private var lastCandidates: List<CandidateSnapshot>? = null
    private var lastFailedRequest: FailedRequest? = null

    private inner class PendingRound(
        val messages: MutableList<ChatMessage>,
        val deferred: List<PendingDraft>,
        val config: ChatCredentials.Ready,
        val deepThinking: Boolean,
        val reviewDriven: Boolean,
        val executed: Boolean,
        val rejectedIds: Set<String>,
        val priorTrace: String?,
        val sourceImageUri: String?
    )

    private data class RetryImage(
        val text: String,
        val path: String,
        val name: String?,
        val messageId: String
    )

    private data class FailedRequest(
        val messages: MutableList<ChatMessage>,
        val config: ChatCredentials.Ready,
        val deepThinking: Boolean,
        val deferCreate: Boolean,
        val deferMutation: Boolean,
        val reviewDriven: Boolean,
        val executed: Boolean,
        val rejectedIds: Set<String>,
        val priorTrace: String?,
        val sourceImageUri: String? = null,
        val retryImage: RetryImage? = null
    )

    private class RoundContext(
        val messages: MutableList<ChatMessage>,
        val config: ChatCredentials.Ready,
        val deepThinking: Boolean,
        var deferCreate: Boolean,
        var deferMutation: Boolean,
        var reviewDriven: Boolean,
        var executed: Boolean,
        val rejectedIds: MutableSet<String>,
        var priorTrace: String?,
        val sourceImageUri: String? = null
    )

    private fun snapshotRequest(ctx: RoundContext): FailedRequest = FailedRequest(
        messages = ctx.messages,
        config = ctx.config,
        deepThinking = ctx.deepThinking,
        deferCreate = ctx.deferCreate,
        deferMutation = ctx.deferMutation,
        reviewDriven = ctx.reviewDriven,
        executed = ctx.executed,
        rejectedIds = ctx.rejectedIds.toSet(),
        priorTrace = ctx.priorTrace,
        sourceImageUri = ctx.sourceImageUri
    )

    private data class ToolOutcome(
        val text: String,
        val executed: Boolean = false,
        val deferred: PendingDraft? = null,
        val candidates: List<Entry>? = null,
        val reviewDriven: Boolean = false
    )

    init {
        scope.launch {
            messageRepository.observeRecent(MESSAGE_LIMIT).collect { messages ->
                _state.update { it.copy(messages = messages) }
            }
        }
        scope.launch {
            providerProfileRepository.observeAll().collect { profiles ->
                val current = profiles.firstOrNull { it.isCurrent }
                val issue = when {
                    current == null -> "尚未配置模型服务，请到设置中添加。"
                    !current.hasApiKey -> "当前模型服务未填写 API Key，请到设置中补充。"
                    else -> null
                }
                _state.update {
                    it.copy(
                        configurationIssue = issue,
                        currentPresetKey = current?.presetKey,
                        currentTextModel = current?.textModel.orEmpty(),
                        currentImageModel = current
                            ?.let { profile ->
                                ImageAttachmentSupport.resolveImageModel(profile.imageModel, profile.presetKey)
                            }
                            .orEmpty()
                    )
                }
            }
        }
    }

    fun send(
        text: String,
        imagePath: String? = null,
        imageName: String? = null
    ): Boolean {
        val content = text.trim()
        if (content.isEmpty() && imagePath == null) return false
        if (_state.value.sending || _state.value.drafts.isNotEmpty()) return false
        if (imagePath != null && _state.value.currentImageModel.isBlank()) {
            fail("当前模型服务不支持图片理解，请到设置中配置图片模型（如 GLM-4V）。", retryable = false)
            return false
        }
        lastFailedRequest = null
        _state.update { it.copy(sending = true, transientError = null, canRetry = false) }
        streamingJob = scope.launch {
            try {
                runSend(content, imagePath, imageName)
            } catch (e: CancellationException) {
            } catch (e: Exception) {
                fail("请求失败：${e.message ?: "未知错误"}", retryable = false)
            } finally {
                streamingJob = null
                _state.update { it.copy(sending = false) }
            }
        }
        return true
    }

    fun stopGenerating() {
        if (!_state.value.sending) return
        streamingJob?.cancel()
        streamingJob = null
        lastFailedRequest = null
        pendingRound = null
        _state.update { it.copy(sending = false, canRetry = false) }
    }

    fun retryLastRequest() {
        val request = lastFailedRequest ?: return
        if (_state.value.sending) return
        lastFailedRequest = null
        _state.update { it.copy(sending = true, transientError = null, canRetry = false) }
        streamingJob = scope.launch {
            try {
                val retryImage = request.retryImage
                if (retryImage != null) {
                    runSend(
                        content = retryImage.text,
                        imagePath = retryImage.path,
                        imageName = retryImage.name,
                        existingMessageId = retryImage.messageId
                    )
                } else {
                    runLoop(
                        RoundContext(
                            messages = request.messages,
                            config = request.config,
                            deepThinking = request.deepThinking,
                            deferCreate = request.deferCreate,
                            deferMutation = request.deferMutation,
                            reviewDriven = request.reviewDriven,
                            executed = request.executed,
                            rejectedIds = request.rejectedIds.toMutableSet(),
                            priorTrace = request.priorTrace,
                            sourceImageUri = request.sourceImageUri
                        ),
                        userText = "",
                        allowGuard = false
                    )
                }
            } catch (e: CancellationException) {
            } catch (e: Exception) {
                fail("请求失败：${e.message ?: "未知错误"}", retryable = false)
            } finally {
                streamingJob = null
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun toggleDraft(id: String) {
        _state.update { current ->
            val selected = if (id in current.selectedDraftIds) {
                current.selectedDraftIds - id
            } else {
                current.selectedDraftIds + id
            }
            current.copy(selectedDraftIds = selected)
        }
    }

    fun confirmSelected() {
        val current = _state.value
        val round = pendingRound ?: return
        if (current.drafts.isEmpty() || current.sending) return
        val selected = current.drafts.filter { it.id in current.selectedDraftIds }
        val skipped = current.drafts.filterNot { it.id in current.selectedDraftIds }
        if (selected.isEmpty()) {
            discardAll()
            return
        }
        val frozen = FrozenDraftCard(
            id = Ulid.newId(),
            drafts = current.drafts,
            selectedIds = current.selectedDraftIds,
            anchorIndex = current.messages.size
        )
        pendingRound = null
        streamingJob = scope.launch {
            try {
                _state.update {
                    it.copy(
                        sending = true,
                        drafts = emptyList(),
                        selectedDraftIds = emptySet(),
                        frozenDraftCards = it.frozenDraftCards + frozen
                    )
                }
                var executedCount = 0
                val executedNotes = mutableListOf<String>()
                selected.forEach { draft ->
                    val text = createBlockReason(draft) ?: run {
                        val result = draftExecutor.execute(draft)
                        if (result.success) {
                            executedCount++
                            result.createdEntry?.let { entry ->
                                rejectedFingerprintRepository.remove(EntryFingerprint.of(entry))
                            }
                        }
                        result.message + (result.createdEntry?.let { todoTimeFollowup(it) } ?: "")
                    }
                    executedNotes += text.replace('\n', ' ').take(120)
                    round.messages += ChatMessage.tool(draft.toolCallId, text)
                }
                skipped.forEach { draft ->
                    round.messages += ChatMessage.tool(draft.toolCallId, SKIPPED_TEXT)
                }
                recordRejections(skipped)
                val skippedRejectedIds = skipped.mapNotNull { draft ->
                    when (draft) {
                        is PendingDraft.UpdateEntry -> draft.before.id
                        is PendingDraft.CancelEntry -> draft.entry.id
                        is PendingDraft.DeleteEntry -> draft.entry.id
                        else -> null
                    }
                }
                runLoop(
                    RoundContext(
                        messages = round.messages,
                        config = round.config,
                        deepThinking = round.deepThinking,
                        deferCreate = skipped.isNotEmpty(),
                        deferMutation = skipped.isNotEmpty(),
                        reviewDriven = round.reviewDriven,
                        executed = round.executed || executedCount > 0,
                        rejectedIds = (round.rejectedIds + skippedRejectedIds).toMutableSet(),
                        priorTrace = listOfNotNull(
                            round.priorTrace,
                            buildString {
                                append("卡片确认执行：")
                                append(executedNotes.joinToString("；"))
                                if (skipped.isNotEmpty()) {
                                    append("；跳过 ${skipped.size} 条未执行")
                                }
                            }.take(600)
                        ).joinToString("；").ifBlank { null },
                        sourceImageUri = round.sourceImageUri
                    ),
                    userText = "",
                    allowGuard = false
                )
            } catch (e: CancellationException) {
            } catch (e: Exception) {
                fail("处理失败：${e.message ?: "未知错误"}", retryable = false)
            } finally {
                streamingJob = null
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun discardAll() {
        val current = _state.value
        val round = pendingRound ?: return
        if (current.drafts.isEmpty() || current.sending) return
        val frozen = FrozenDraftCard(
            id = Ulid.newId(),
            drafts = current.drafts,
            selectedIds = current.selectedDraftIds,
            anchorIndex = current.messages.size
        )
        val rejectedEntryIds = current.drafts.mapNotNull { draft ->
            when (draft) {
                is PendingDraft.UpdateEntry -> draft.before.id
                is PendingDraft.CancelEntry -> draft.entry.id
                is PendingDraft.DeleteEntry -> draft.entry.id
                else -> null
            }
        }
        pendingRound = null
        streamingJob = scope.launch {
            try {
                recordRejections(current.drafts)
                _state.update {
                    it.copy(
                        sending = true,
                        drafts = emptyList(),
                        selectedDraftIds = emptySet(),
                        frozenDraftCards = it.frozenDraftCards + frozen
                    )
                }
                current.drafts.forEach { draft ->
                    round.messages += ChatMessage.tool(draft.toolCallId, REJECTED_TEXT)
                }
                runLoop(
                    RoundContext(
                        messages = round.messages,
                        config = round.config,
                        deepThinking = round.deepThinking,
                        deferCreate = true,
                        deferMutation = true,
                        reviewDriven = round.reviewDriven,
                        executed = round.executed,
                        rejectedIds = (round.rejectedIds + rejectedEntryIds).toMutableSet(),
                        priorTrace = listOfNotNull(
                            round.priorTrace,
                            "用户在确认卡片上放弃了全部 ${current.drafts.size} 条操作，未执行"
                        ).joinToString("；"),
                        sourceImageUri = round.sourceImageUri
                    ),
                    userText = "",
                    allowGuard = false
                )
            } catch (e: CancellationException) {
            } catch (e: Exception) {
                fail("处理失败：${e.message ?: "未知错误"}", retryable = false)
            } finally {
                streamingJob = null
                _state.update { it.copy(sending = false) }
            }
        }
    }

    fun clearTransientError() {
        lastFailedRequest = null
        _state.update { it.copy(transientError = null, canRetry = false) }
    }

    fun setTestResult(caseId: String, passed: Boolean) {
        _testResults.update { it + (caseId to passed) }
    }

    fun clearTestResult(caseId: String) {
        _testResults.update { it - caseId }
    }

    fun deleteMessage(id: String) {
        scope.launch {
            val message = messageRepository.getById(id)
            messageRepository.delete(id)
            ImageAttachmentStore.delete(message?.resolvedAttachmentUri)
        }
    }

    fun clearMessages() {
        scope.launch {
            val attachmentPaths = messageRepository.attachmentUris()
            messageRepository.clearAll()
            attachmentPaths.forEach { path -> ImageAttachmentStore.delete(path) }
            pendingRound = null
            lastCandidates = null
            lastFailedRequest = null
            _state.update { it.copy(drafts = emptyList(), frozenDraftCards = emptyList(), selectedDraftIds = emptySet()) }
        }
    }

    fun clearScheduleData() {
        scope.launch {
            entryRepository.clearAll()
            rejectedFingerprintRepository.clear()
            pendingRound = null
            lastCandidates = null
            lastFailedRequest = null
            _state.update { it.copy(drafts = emptyList(), frozenDraftCards = emptyList(), selectedDraftIds = emptySet()) }
        }
    }

    private suspend fun runSend(
        content: String,
        imagePath: String? = null,
        imageName: String? = null,
        existingMessageId: String? = null
    ) {
        val credentials = providerProfileRepository.currentChatCredentials()
        if (credentials is ChatCredentials.Missing) {
            fail(credentials.message, retryable = false)
            return
        }
        credentials as ChatCredentials.Ready
        val imageModel = if (imagePath != null) {
            ImageAttachmentSupport.resolveImageModel(credentials.imageModel, credentials.presetKey)
        } else {
            null
        }
        if (imagePath != null && imageModel.isNullOrBlank()) {
            fail("当前模型服务不支持图片理解，请到设置中配置图片模型（如 GLM-4V）。", retryable = false)
            return
        }
        val settings = settingsRepository.read()
        rejectedFingerprintRepository.clear()
        val history = messageRepository.observeRecent(HISTORY_LIMIT).first()
        val messageId = existingMessageId ?: Ulid.newId()
        if (existingMessageId == null) {
            messageRepository.append(
                Message(
                    id = messageId,
                    role = MessageRole.USER,
                    text = content.ifBlank { null },
                    attachmentKind = imagePath?.let { AttachmentKind.IMAGE },
                    attachmentUri = imagePath,
                    attachmentName = imageName,
                    createdAt = now()
                )
            )
        }
        val digest = if (imagePath != null) {
            transcribeImage(
                config = credentials,
                imageModel = imageModel.orEmpty(),
                imagePath = imagePath,
                userText = content,
                messageId = messageId
            ) ?: return
        } else {
            null
        }
        val system = promptBuilder.buildSystem(loadEntries(), loadMemories(), lastCandidates)
        val userContent = ImageAttachmentSupport.buildCurrentUserContent(content, digest)
        val recentHistory = history
            .filter { it.id != messageId }
            .filter { it.text?.isNotBlank() == true || it.resolvedAttachmentUri != null }
            .takeLast(HISTORY_LIMIT)
        val recentAttachmentIds = recentHistory
            .filter { it.resolvedAttachmentUri != null }
            .takeLast(2)
            .map { it.id }
            .toSet()
        val messages = mutableListOf<ChatMessage>().apply {
            add(ChatMessage.system(system))
            recentHistory.forEach { message ->
                if (message.role == MessageRole.USER) {
                    val digest = message.attachmentDigest?.let { raw ->
                        if (message.id in recentAttachmentIds) {
                            raw
                        } else {
                            raw.take(ImageAttachmentSupport.HISTORY_COMPACT_LIMIT)
                        }
                    }
                    add(
                        ChatMessage.user(
                            ImageAttachmentSupport.buildHistoryUserContent(
                                userText = message.text,
                                digest = digest,
                                kind = message.resolvedAttachmentKind
                            )
                        )
                    )
                } else {
                    val trace = message.trace
                    val text = if (trace.isNullOrBlank()) {
                        message.text.orEmpty()
                    } else {
                        "${message.text.orEmpty()}\n（本轮工具轨迹：$trace）"
                    }
                    add(ChatMessage.assistant(text))
                }
            }
            add(ChatMessage.user(userContent))
        }
        lastCandidates = null
        runLoop(
            RoundContext(
                messages = messages,
                config = credentials,
                deepThinking = settings.deepThinkingEnabled,
                deferCreate = settings.confirmCreate,
                deferMutation = settings.confirmModifyCancel,
                reviewDriven = false,
                executed = false,
                rejectedIds = mutableSetOf(),
                priorTrace = null,
                sourceImageUri = imagePath
            ),
            userText = content,
            allowGuard = true
        )
    }

    private suspend fun transcribeImage(
        config: ChatCredentials.Ready,
        imageModel: String,
        imagePath: String,
        userText: String,
        messageId: String
    ): String? {
        val bytes = ImageAttachmentStore.readBytes(imagePath)
        if (bytes == null || bytes.isEmpty()) {
            fail("图片读取失败，请重新选择图片。", retryable = false)
            return null
        }
        val instruction = ImageAttachmentSupport.buildVisionInstruction(userText)
        val started = System.currentTimeMillis()
        val result = modelGateway.transcribeImage(
            baseUrl = config.baseUrl,
            apiKey = config.apiKey,
            model = imageModel,
            imageBytes = bytes,
            mimeType = "image/jpeg",
            systemPrompt = ImageAttachmentSupport.VISION_SYSTEM_PROMPT,
            instruction = instruction
        )
        val logId = startDebugLog(
            messages = listOf(
                ChatMessage.system("【视觉转写请求】model=$imageModel，图片 ${bytes.size} 字节"),
                ChatMessage.user(instruction)
            ),
            outcome = ChatCompletionOutcome(
                success = result.success,
                content = result.content,
                rawAssistant = result.content?.let { ChatMessage.assistant(it) },
                errorMessage = result.message,
                category = result.category
            ),
            durationMillis = System.currentTimeMillis() - started
        )
        if (!result.success) {
            finishDebugLog(logId, emptyList(), DebugFinishKind.ERROR)
            lastFailedRequest = FailedRequest(
                messages = mutableListOf(),
                config = config,
                deepThinking = false,
                deferCreate = false,
                deferMutation = false,
                reviewDriven = false,
                executed = false,
                rejectedIds = emptySet(),
                priorTrace = null,
                sourceImageUri = imagePath,
                retryImage = RetryImage(userText, imagePath, null, messageId)
            )
            fail(result.message ?: "图片识别失败", retryable = result.category?.isRetryable ?: true)
            return null
        }
        val digest = result.content?.trim()?.take(ImageAttachmentSupport.DIGEST_LIMIT)
        if (digest.isNullOrBlank()) {
            finishDebugLog(logId, emptyList(), DebugFinishKind.EMPTY_FAIL)
            fail("图片识别没有返回内容，请重试", retryable = true)
            return null
        }
        messageRepository.updateAttachmentDigest(messageId, digest)
        finishDebugLog(logId, emptyList(), DebugFinishKind.REPLY)
        return digest
    }

    private suspend fun runLoop(ctx: RoundContext, userText: String, allowGuard: Boolean) {
        var guardUsed = false
        var imageGuardUsed = false
        var emptyRetries = 0
        var toolRounds = 0
        var activeLogId: String? = null
        try {
            while (toolRounds < MAX_ROUNDS) {
                val requestStart = System.currentTimeMillis()
                val completion = modelGateway.chatWithTools(
                    baseUrl = ctx.config.baseUrl,
                    apiKey = ctx.config.apiKey,
                    model = ctx.config.model,
                    messages = ctx.messages,
                    tools = AgentTools.json(),
                    maxTokens = if (ctx.sourceImageUri != null) {
                        ChatModelGateway.IMAGE_TURN_MAX_TOKENS
                    } else {
                        ChatModelGateway.DEFAULT_MAX_TOKENS
                    },
                    presetKey = ctx.config.presetKey,
                    deepThinking = ctx.deepThinking
                )
                val logId = startDebugLog(ctx.messages, completion, System.currentTimeMillis() - requestStart)
                activeLogId = logId
                if (!completion.success) {
                    lastFailedRequest = snapshotRequest(ctx)
                    fail(completion.errorMessage ?: "请求失败", retryable = completion.category?.isRetryable ?: true)
                    return
                }

                if (completion.toolCalls.isEmpty()) {
                    val text = completion.content?.trim()
                    if (text.isNullOrBlank()) {
                        if (emptyRetries < 1) {
                            emptyRetries++
                            finishDebugLog(logId, emptyList(), DebugFinishKind.EMPTY_RETRY)
                            continue
                        }
                        finishDebugLog(logId, emptyList(), DebugFinishKind.EMPTY_FAIL)
                        lastFailedRequest = snapshotRequest(ctx)
                        fail("AI 没有返回内容，请点击重试", retryable = true)
                        return
                    }
                    if (allowGuard && !ctx.executed && needsImageGuard(ctx, userText, text)) {
                        if (!imageGuardUsed) {
                            imageGuardUsed = true
                            ctx.messages += ChatMessage.assistant(text)
                            ctx.messages += ChatMessage.user(buildImageGuardInstruction())
                            finishDebugLog(logId, emptyList(), DebugFinishKind.GUARD)
                            continue
                        }
                        appendAssistant(IMAGE_GUARD_FAIL_TEXT, emptyList(), ctx.priorTrace)
                        finishDebugLog(logId, emptyList(), DebugFinishKind.GUARD_FAIL)
                        return
                    }
                    if (allowGuard && !ctx.executed && needsGuard(userText, text)) {
                        if (!guardUsed) {
                            guardUsed = true
                            ctx.messages += ChatMessage.assistant(text)
                            ctx.messages += ChatMessage.user(buildGuardInstruction())
                            finishDebugLog(logId, emptyList(), DebugFinishKind.GUARD)
                            continue
                        }
                        appendAssistant(GUARD_FAIL_TEXT, emptyList(), ctx.priorTrace)
                        finishDebugLog(logId, emptyList(), DebugFinishKind.GUARD_FAIL)
                        return
                    }
                    appendAssistant(text, emptyList(), ctx.priorTrace)
                    finishDebugLog(logId, emptyList(), DebugFinishKind.REPLY)
                    return
                }
                emptyRetries = 0

                completion.rawAssistant?.let { ctx.messages += it }

                val deferred = mutableListOf<PendingDraft>()
                val traces = mutableListOf<ChatToolTrace>()
                var roundKind = DebugFinishKind.TOOLS
                for (call in completion.toolCalls) {
                    if (call.name == AgentTools.SUBMIT_REPLY) {
                        val claim = call.arguments.optString("claim").uppercase()
                        val text = call.arguments.optString("text").trim()
                        if (completion.toolCalls.size > 1) {
                            ctx.messages += ChatMessage.tool(call.id, MIXED_SUBMIT_TEXT)
                            traces += ChatToolTrace(call.name, call.arguments.toString(), MIXED_SUBMIT_TEXT)
                            roundKind = DebugFinishKind.MIXED_SUBMIT
                            continue
                        }
                        if (text.isEmpty()) {
                            ctx.messages += ChatMessage.tool(call.id, EMPTY_SUBMIT_TEXT)
                            traces += ChatToolTrace(call.name, call.arguments.toString(), EMPTY_SUBMIT_TEXT)
                            roundKind = DebugFinishKind.EMPTY_SUBMIT
                            continue
                        }
                        if (claim == "EXECUTED" && !ctx.executed) {
                            ctx.messages += ChatMessage.tool(call.id, CLAIM_CORRECTION)
                            traces += ChatToolTrace(call.name, call.arguments.toString(), CLAIM_CORRECTION)
                            roundKind = DebugFinishKind.CLAIM_CORRECTED
                            continue
                        }
                        if (allowGuard && !ctx.executed && needsImageGuard(ctx, userText, text)) {
                            if (!imageGuardUsed) {
                                imageGuardUsed = true
                                ctx.messages += ChatMessage.tool(call.id, buildImageGuardInstruction())
                                traces += ChatToolTrace(
                                    call.name,
                                    call.arguments.toString(),
                                    "图片守卫纠偏：未执行"
                                )
                                roundKind = DebugFinishKind.GUARD
                                continue
                            }
                            appendAssistant(IMAGE_GUARD_FAIL_TEXT, emptyList(), ctx.priorTrace)
                            finishDebugLog(logId, traces, DebugFinishKind.GUARD_FAIL)
                            return
                        }
                        if (allowGuard && !ctx.executed && needsGuard(userText, text)) {
                            if (!guardUsed) {
                                guardUsed = true
                                ctx.messages += ChatMessage.tool(call.id, buildGuardInstruction())
                                traces += ChatToolTrace(call.name, call.arguments.toString(), "守卫纠偏：未执行")
                                roundKind = DebugFinishKind.GUARD
                                continue
                            }
                            appendAssistant(GUARD_FAIL_TEXT, emptyList(), ctx.priorTrace)
                            finishDebugLog(logId, traces, DebugFinishKind.GUARD_FAIL)
                            return
                        }
                        traces += ChatToolTrace(call.name, call.arguments.toString(), text)
                        appendAssistant(text, traces, ctx.priorTrace)
                        finishDebugLog(logId, traces, DebugFinishKind.REPLY)
                        return
                    }
                    val deferThis = when (call.name) {
                        AgentTools.CREATE_ENTRY -> ctx.deferCreate && !ctx.executed
                        AgentTools.UPDATE_ENTRY -> (ctx.deferMutation && !ctx.executed) || ctx.reviewDriven
                        AgentTools.CANCEL_ENTRY -> ctx.deferMutation && !ctx.executed
                        AgentTools.DELETE_ENTRY -> true
                        else -> false
                    }
                    val result = executeTool(call, deferThis, ctx.rejectedIds, ctx.sourceImageUri)
                    traces += ChatToolTrace(
                        name = call.name,
                        arguments = call.arguments.toString(),
                        result = result.text,
                        deferred = result.deferred != null,
                        executed = result.executed
                    )
                    if (result.candidates != null) {
                        lastCandidates = result.candidates.map {
                            CandidateSnapshot(
                                id = it.id,
                                category = it.category.name,
                                title = it.title,
                                date = it.date?.localDate?.toString(),
                                time = it.startTime?.display(),
                                allDay = it.allDay
                            )
                        }
                    } else if (call.name == AgentTools.UPDATE_ENTRY || call.name == AgentTools.CANCEL_ENTRY ||
                        call.name == AgentTools.DELETE_ENTRY || call.name == AgentTools.COMPLETE_ENTRY
                    ) {
                        lastCandidates = null
                    }
                    if (result.deferred != null) {
                        deferred += result.deferred
                    } else {
                        ctx.messages += ChatMessage.tool(call.id, result.text)
                    }
                    if (result.executed) ctx.executed = true
                    if (result.reviewDriven) ctx.reviewDriven = true
                }

                if (deferred.isNotEmpty()) {
                    pendingRound = PendingRound(
                        messages = ctx.messages,
                        deferred = deferred,
                        config = ctx.config,
                        deepThinking = ctx.deepThinking,
                        reviewDriven = ctx.reviewDriven,
                        executed = ctx.executed,
                        rejectedIds = ctx.rejectedIds.toSet(),
                        priorTrace = ctx.priorTrace,
                        sourceImageUri = ctx.sourceImageUri
                    )
                    finishDebugLog(logId, traces, DebugFinishKind.DEFER)
                    _state.update {
                        it.copy(
                            drafts = deferred,
                            selectedDraftIds = deferred.map { draft -> draft.id }.toSet(),
                            sending = false
                        )
                    }
                    return
                }
                finishDebugLog(logId, traces, roundKind)
                toolRounds++
            }
            _debugLogs.value.lastOrNull()?.let { log ->
                if (log.finishKind == DebugFinishKind.TOOLS) {
                    finishDebugLog(log.id, log.toolTraces, DebugFinishKind.MAX_ROUNDS)
                }
            }
            lastFailedRequest = snapshotRequest(ctx)
            fail("AI 工具调用轮次过多，请简化请求后重试", retryable = true)
        } catch (e: CancellationException) {
            activeLogId?.let { markLogInterrupted(it) }
            throw e
        } catch (e: Exception) {
            repairToolResponses(ctx.messages)
            activeLogId?.let { markLogInterrupted(it) }
            lastFailedRequest = snapshotRequest(ctx)
            fail("请求失败：${e.message ?: "未知错误"}", retryable = true)
        }
    }

    private suspend fun executeTool(
        call: ChatToolCall,
        defer: Boolean,
        rejectedIds: MutableSet<String>,
        sourceImageUri: String?
    ): ToolOutcome = when (call.name) {
        AgentTools.CREATE_ENTRY -> handleCreate(call, defer, sourceImageUri)
        AgentTools.UPDATE_ENTRY -> handleUpdate(call, defer, rejectedIds)
        AgentTools.CANCEL_ENTRY -> handleStatusChange(call, defer, rejectedIds, delete = false)
        AgentTools.DELETE_ENTRY -> handleStatusChange(call, defer, rejectedIds, delete = true)
        AgentTools.COMPLETE_ENTRY -> handleComplete(call, rejectedIds)
        AgentTools.QUERY_ENTRIES -> handleQuery(call)
        AgentTools.FIND_FREE_SLOTS -> handleFreeSlots(call)
        AgentTools.REVIEW_DAY_PLAN -> handleReview(call)
        AgentTools.SAVE_MEMORY -> handleSaveMemory(call)
        AgentTools.QUERY_MEMORY -> handleQueryMemory(call)
        AgentTools.UPDATE_MEMORY -> handleUpdateMemory(call)
        AgentTools.DELETE_MEMORY -> handleDeleteMemory(call)
        else -> ToolOutcome("未知工具：${call.name}")
    }

    private suspend fun handleCreate(
        call: ChatToolCall,
        defer: Boolean,
        sourceImageUri: String?
    ): ToolOutcome {
        val args = call.arguments
        val now = clock.now()
        val warnings = mutableListOf<String>()
        val category = parseCategory(args.optString("type"))
        val title = args.stringOrNull("title")?.ifBlank { null } ?: "未命名事项"
        val allDay = args.optBoolean("is_all_day", false)
        var date: LocalDate? = null
        var start: LocalTime? = null
        var end: LocalTime? = null

        args.stringOrNull("date")?.let { text ->
            when (val parsed = TimeParser.parse(text, now)) {
                is TimeParseResult.Parsed -> date = parsed.date
                is TimeParseResult.Clarify -> return clarifyOutcome(parsed.reason)
                TimeParseResult.Unrecognized -> return ToolOutcome(
                    "未创建：日期「$text」无法识别，请先用自然语言向用户确认是哪一天，再调用 create_entry。"
                )
            }
        }
        args.stringOrNull("time")?.let { text ->
            when (val parsed = TimeParser.parse(text, now)) {
                is TimeParseResult.Parsed -> start = parsed.start ?: parsed.end
                is TimeParseResult.Clarify -> return clarifyOutcome(parsed.reason)
                TimeParseResult.Unrecognized -> warnings += "时刻「$text」无法识别，已置空。"
            }
        }
        args.stringOrNull("end_time")?.let { text ->
            when (val parsed = TimeParser.parse(text, now)) {
                is TimeParseResult.Parsed -> end = parsed.start ?: parsed.end
                else -> warnings += "结束时刻「$text」无法识别，已置空。"
            }
        }

        if (category == EntryCategory.SCHEDULE && date == null) {
            return ToolOutcome("未创建：这条日程还没有日期。请先向用户确认是哪一天，再调用 create_entry。")
        }
        if (start != null && date == null) {
            return ToolOutcome("未创建：只给了时刻没有日期。请先向用户确认是哪一天，再调用 create_entry。")
        }
        if (category == EntryCategory.TODO && date == null && start == null) {
            date = clock.today()
        }
        if (date != null && start != null && !LocalDateTime.of(date, start).isAfter(now)) {
            val timeText = "%02d:%02d".format(start!!.hour, start!!.minute)
            return ToolOutcome(
                "未创建：${date.monthValue}月${date.dayOfMonth}日 $timeText 已经过去。" +
                    "请先向用户确认他指的是不是明天或其他时间，确认后再调用。"
            )
        }
        if (date != null && start == null && date.isBefore(clock.today())) {
            return ToolOutcome("未创建：该日期已经过去。请先向用户确认他指的是哪一天。")
        }

        val eligible = !allDay && date != null && start != null
        val remindMinutes = when {
            !eligible -> null
            args.has("remind_minutes") && !args.isNull("remind_minutes") ->
                args.optInt("remind_minutes", -1).takeIf { it >= 0 }
            category == EntryCategory.SCHEDULE -> when (parsePriority(args)) {
                EntryPriority.HIGH -> 1440
                EntryPriority.NORMAL -> 30
                else -> null
            }
            else -> null
        }
        val endTime = if (category == EntryCategory.SCHEDULE && eligible && end != null) end else null

        val entry = Entry(
            id = Ulid.newId(),
            category = category,
            title = title,
            note = args.stringOrNull("note"),
            date = date?.let { EntryDate.of(it) },
            startTime = start?.let { MinuteOfDay.fromLocalTime(it) },
            endTime = endTime?.let { MinuteOfDay.fromLocalTime(it) },
            allDay = allDay,
            location = args.stringOrNull("location"),
            participants = args.stringOrNull("attendees"),
            scope = parseScope(args),
            priority = parsePriority(args),
            repeatRule = parseRecurrence(args),
            reminderEnabled = remindMinutes != null,
            remindBefore = remindMinutes?.let { RemindBefore(it) },
            status = EntryStatus.ACTIVE,
            source = if (sourceImageUri != null) EntrySource.CONVERSATION_IMAGE else EntrySource.CONVERSATION_TEXT,
            sourceImageUri = sourceImageUri,
            createdAt = AbsoluteInstant.of(now, clock.zone()),
            updatedAt = AbsoluteInstant.of(now, clock.zone())
        )

        val entries = loadEntries()
        val fingerprint = EntryFingerprint.of(entry)
        val existing = entries.firstOrNull {
            it.status == EntryStatus.ACTIVE && EntryFingerprint.of(it) == fingerprint
        }
        if (existing != null) {
            return ToolOutcome(
                "该事项已存在（${existing.title}），未重复创建；不要再调用 create_entry，继续处理其余事项即可。"
            )
        }
        if (rejectedFingerprintRepository.contains(fingerprint)) {
            return ToolOutcome(REJECTED_INTERCEPT_TEXT)
        }
        if (defer) {
            return ToolOutcome("", deferred = PendingDraft.CreateEntry(call.id, entry))
        }
        entryRepository.create(entry, AuditActor.ASSISTANT)
        rejectedFingerprintRepository.remove(fingerprint)
        val suffix = reminderSuffix(entry)
        return ToolOutcome(
            "已成功创建事项：${entry.title}$suffix" +
                warnings.joinToString("") { "\n注意：$it" } +
                todoTimeFollowup(entry),
            executed = true
        )
    }

    private fun needsKeywordConfirmation(keyword: String?, hasId: Boolean): Boolean =
        !hasId && keyword != null && keyword.filterNot { it.isWhitespace() }.length <= 2

    private suspend fun handleUpdate(
        call: ChatToolCall,
        defer: Boolean,
        rejectedIds: MutableSet<String>
    ): ToolOutcome {
        val args = call.arguments
        when (val target = locateTarget(args.stringOrNull("id"), args.stringOrNull("title_keyword"))) {
            is EntryTarget.One -> {
                if (target.entry.id in rejectedIds) {
                    return ToolOutcome(REJECTED_INTERCEPT_TEXT)
                }
                val keyword = args.stringOrNull("title_keyword")
                if (needsKeywordConfirmation(keyword, args.stringOrNull("id") != null)) {
                    return ToolOutcome(
                        "系统校验：短关键词「${keyword ?: ""}」只匹配到「${target.entry.title}」，可能有歧义。" +
                            "请先用自然语言向用户确认是否指这一条（标题、日期、时间），确认后再用 id 调用工具；不要直接执行。"
                    )
                }
                val outcome = applyUpdate(target.entry, args)
                if (outcome.changes.isEmpty()) {
                    return ToolOutcome("没有需要修改的字段，事项未变化：${target.entry.title}")
                }
                val after = outcome.after
                if (defer) {
                    return ToolOutcome(
                        "",
                        deferred = PendingDraft.UpdateEntry(call.id, target.entry, after, outcome.changes)
                    )
                }
                entryRepository.update(after, AuditActor.ASSISTANT)
                return ToolOutcome(
                    "已成功修改事项：${after.title}" +
                        outcome.warnings.joinToString("") { "\n注意：$it" },
                    executed = true
                )
            }
            is EntryTarget.Many -> return candidatesOutcome(target.matches)
            EntryTarget.Archived -> return ToolOutcome(ARCHIVED_TEXT)
            EntryTarget.NotFound -> return ToolOutcome(NOT_FOUND_TEXT)
            EntryTarget.MissingParam -> return ToolOutcome(MISSING_PARAM_TEXT)
        }
    }

    private suspend fun handleStatusChange(
        call: ChatToolCall,
        defer: Boolean,
        rejectedIds: MutableSet<String>,
        delete: Boolean
    ): ToolOutcome {
        val args = call.arguments
        when (val target = locateTarget(args.stringOrNull("id"), args.stringOrNull("title_keyword") ?: args.stringOrNull("title"))) {
            is EntryTarget.One -> {
                if (target.entry.id in rejectedIds) {
                    return ToolOutcome(REJECTED_INTERCEPT_TEXT)
                }
                val keyword = args.stringOrNull("title_keyword") ?: args.stringOrNull("title")
                if (needsKeywordConfirmation(keyword, args.stringOrNull("id") != null)) {
                    return ToolOutcome(
                        "系统校验：短关键词「${keyword ?: ""}」只匹配到「${target.entry.title}」，可能有歧义。" +
                            "请先用自然语言向用户确认是否指这一条（标题、日期、时间），确认后再用 id 调用工具；不要直接执行。"
                    )
                }
                val draft = if (delete) {
                    PendingDraft.DeleteEntry(call.id, target.entry)
                } else {
                    PendingDraft.CancelEntry(call.id, target.entry)
                }
                if (delete || defer) {
                    return ToolOutcome("", deferred = draft)
                }
                val result = draftExecutor.execute(draft)
                return ToolOutcome(result.message, executed = result.success)
            }
            is EntryTarget.Many -> return candidatesOutcome(target.matches)
            EntryTarget.Archived -> return ToolOutcome(ARCHIVED_TEXT)
            EntryTarget.NotFound -> return ToolOutcome(NOT_FOUND_TEXT)
            EntryTarget.MissingParam -> return ToolOutcome(MISSING_PARAM_TEXT)
        }
    }

    private suspend fun handleComplete(
        call: ChatToolCall,
        rejectedIds: MutableSet<String>
    ): ToolOutcome {
        val args = call.arguments
        when (val target = locateTarget(args.stringOrNull("id"), args.stringOrNull("title_keyword") ?: args.stringOrNull("title"))) {
            is EntryTarget.One -> {
                if (target.entry.id in rejectedIds) {
                    return ToolOutcome(REJECTED_INTERCEPT_TEXT)
                }
                val keyword = args.stringOrNull("title_keyword") ?: args.stringOrNull("title")
                if (needsKeywordConfirmation(keyword, args.stringOrNull("id") != null)) {
                    return ToolOutcome(
                        "系统校验：短关键词「${keyword ?: ""}」只匹配到「${target.entry.title}」，可能有歧义。" +
                            "请先用自然语言向用户确认是否指这一条（标题、日期、时间），确认后再用 id 调用工具；不要直接执行。"
                    )
                }
                entryRepository.setStatus(target.entry.id, EntryStatus.COMPLETED, AuditActor.ASSISTANT)
                return ToolOutcome("已完成事项：${target.entry.title}", executed = true)
            }
            is EntryTarget.Many -> return candidatesOutcome(target.matches)
            EntryTarget.Archived -> return ToolOutcome(ARCHIVED_TEXT)
            EntryTarget.NotFound -> return ToolOutcome(NOT_FOUND_TEXT)
            EntryTarget.MissingParam -> return ToolOutcome(MISSING_PARAM_TEXT)
        }
    }

    private suspend fun handleQuery(call: ChatToolCall): ToolOutcome {
        val args = call.arguments
        val entries = loadEntries()
        val keyword = args.stringOrNull("keyword")
        val category = args.stringOrNull("category")?.uppercase()
            ?.let { runCatching { EntryCategory.valueOf(it) }.getOrNull() }
        val filtered = entries.filter { entry ->
            entry.status == EntryStatus.ACTIVE &&
                (category == null || entry.category == category) &&
                (keyword == null || entry.title.contains(keyword, ignoreCase = true))
        }
        args.stringOrNull("date")?.let { dateText ->
            return when (val resolution = queryService.resolve(dateText, filtered)) {
                is QueryResolution.Clarification -> ToolOutcome(resolution.message)
                is QueryResolution.Ready -> ToolOutcome(formatPlan(resolution.plan))
            }
        }
        val range = args.stringOrNull("range") ?: "week"
        val today = clock.today()
        return ToolOutcome(
            when (range) {
                "today" -> formatPlan(queryService.collect(filtered, EntryDate.of(today)))
                "tomorrow" -> formatPlan(queryService.collect(filtered, EntryDate.of(today.plusDays(1))))
                "week" -> (0..6).joinToString("\n\n") { offset ->
                    val day = today.plusDays(offset.toLong())
                    "${day}（${weekday(day)}）：\n" + formatPlan(queryService.collect(filtered, EntryDate.of(day)))
                }
                else -> filtered
                    .sortedWith(entryOrder())
                    .joinToString("\n") { "- " + entryLine(it) }
                    .ifBlank { "没有事项。" }
            }
        )
    }

    private suspend fun handleFreeSlots(call: ChatToolCall): ToolOutcome {
        val args = call.arguments
        val now = clock.now()
        val zone = clock.zone()
        val dateText = args.stringOrNull("date") ?: "今天"
        val date = when (val parsed = TimeParser.parse(dateText, now)) {
            is TimeParseResult.Parsed -> parsed.date ?: clock.today()
            else -> return ToolOutcome(
                "日期「$dateText」无法识别，请用自然语言向用户确认具体日期后再查询。"
            )
        }
        val duration = args.intOrNull("duration_minutes")?.coerceIn(15, 1440) ?: 60
        val earliest = parseMinute(args.stringOrNull("earliest")) ?: MinuteOfDay.of(9, 0)
        val latest = parseMinute(args.stringOrNull("latest")) ?: MinuteOfDay.of(18, 0)
        val settings = settingsRepository.read()
        val slots = FreeSlotEngine.find(
            date = EntryDate.of(date),
            entries = loadEntries(),
            now = AbsoluteInstant.of(now, zone),
            zone = zone,
            windowStart = earliest,
            windowEnd = latest,
            expectedMinutes = duration,
            bufferMinutes = settings.bufferMinutes
        )
        if (slots.isEmpty()) {
            return ToolOutcome(
                "$date 在 $earliest–$latest 之间没有长达 $duration 分钟的空闲时段，可建议用户换到明天或其他日期。"
            )
        }
        val list = slots.joinToString("\n") { "${it.start.display()}–${it.end.display()}" }
        return ToolOutcome(
            "$date 的空闲时段如下（已避开已有日程与缓冲）：\n$list\n" +
                "请从中挑最合适的一个推荐给用户；用户确定后用 create_entry 或 update_entry 落库。"
        )
    }

    private suspend fun handleReview(call: ChatToolCall): ToolOutcome {
        val args = call.arguments
        val now = clock.now()
        val zone = clock.zone()
        val dateText = args.stringOrNull("date") ?: "今天"
        val date = when (val parsed = TimeParser.parse(dateText, now)) {
            is TimeParseResult.Parsed -> parsed.date ?: clock.today()
            else -> return ToolOutcome(
                "日期「$dateText」无法识别，请用自然语言向用户确认具体日期后再评审。"
            )
        }
        val settings = settingsRepository.read()
        val review = ReviewEngine.review(
            date = EntryDate.of(date),
            entries = loadEntries().flatMap { RecurrenceExpander.expand(it, EntryDate.of(date), EntryDate.of(date)) },
            bufferMinutes = settings.bufferMinutes,
            now = AbsoluteInstant.of(now, zone),
            zone = zone
        )
        if (review.problems.isEmpty()) {
            return ToolOutcome(
                "$date 没有发现排期问题：告诉用户当天安排合理即可，不要为了凑建议而改动事项。"
            )
        }
        val text = buildString {
            append("$date 发现 ${review.problems.size} 个问题：")
            review.problems.forEachIndexed { index, problem ->
                append("\n${index + 1}. ${problem.message}")
                problem.suggestionSlot?.let { slot ->
                    val target = problem.entries.firstOrNull()
                    target?.let { entry ->
                        append(
                            "\n   可执行改期：对 id=${entry.id} 调用 update_entry（date=\"$date\"，" +
                                "time=\"${slot.start.display()}\"，end_time=\"${slot.end.display()}\"），" +
                                "系统会弹确认卡片让用户审核。"
                        )
                    }
                }
            }
        }
        return ToolOutcome(text, reviewDriven = true)
    }

    private suspend fun handleSaveMemory(call: ChatToolCall): ToolOutcome {
        val args = call.arguments
        val content = args.stringOrNull("content")?.trim().orEmpty()
        if (content.isBlank()) return ToolOutcome("记忆内容为空，未保存")
        val category = parseMemoryCategory(args)
        val anniversaryDate = args.stringOrNull("anniversary_date")?.let { text ->
            (TimeParser.parse(text, clock.now()) as? TimeParseResult.Parsed)?.date
        }
        val monthDay = args.stringOrNull("anniversary_month_day")?.let { text ->
            Regex("""^(\d{1,2})-(\d{1,2})$""").find(text.trim())?.let { match ->
                val month = match.groupValues[1].toInt()
                val day = match.groupValues[2].toInt()
                if (month in 1..12 && day in 1..31) month * 100 + day else null
            }
        }
        val now = clock.now()
        val memory = Memory(
            id = Ulid.newId(),
            category = category,
            title = args.stringOrNull("title"),
            content = content,
            anniversaryDate = anniversaryDate?.let { org.example.personalagent.domain.model.time.EntryDate.of(it) },
            anniversaryMonthDay = monthDay,
            createdAt = AbsoluteInstant.of(now, clock.zone()),
            updatedAt = AbsoluteInstant.of(now, clock.zone())
        )
        memoryRepository.create(memory)
        return ToolOutcome("已成功记住：${memory.title ?: content.take(20)}", executed = true)
    }

    private suspend fun handleQueryMemory(call: ChatToolCall): ToolOutcome {
        val args = call.arguments
        val category = args.stringOrNull("category")?.uppercase()
            ?.let { runCatching { MemoryCategory.valueOf(it) }.getOrNull() }
        val keyword = args.stringOrNull("keyword")
        val list = if (keyword.isNullOrBlank()) {
            memoryRepository.observeAll().first().filter { category == null || it.category == category }
        } else {
            memoryRepository.search(keyword, category)
        }
        if (list.isEmpty()) return ToolOutcome("没有相关记忆。")
        return ToolOutcome(
            list.joinToString("\n") { m ->
                val head = m.title?.let { "$it：" } ?: ""
                "- (id=${m.id}) [${m.category.label()}] $head${m.content}"
            }
        )
    }

    private suspend fun handleUpdateMemory(call: ChatToolCall): ToolOutcome {
        val args = call.arguments
        when (val target = locateMemory(args.stringOrNull("id"), args.stringOrNull("title_keyword"))) {
            is MemoryTarget.One -> {
                var memory = target.memory
                args.stringOrNull("category")?.uppercase()?.let {
                    runCatching { memory = memory.copy(category = MemoryCategory.valueOf(it)) }
                }
                args.stringOrNull("title")?.let { memory = memory.copy(title = it) }
                args.stringOrNull("content")?.let {
                    if (it.isBlank()) return ToolOutcome("记忆内容不能为空，未修改")
                    memory = memory.copy(content = it)
                }
                args.stringOrNull("anniversary_date")?.let { text ->
                    memory = memory.copy(
                        anniversaryDate = (TimeParser.parse(text, clock.now()) as? TimeParseResult.Parsed)
                            ?.date?.let { org.example.personalagent.domain.model.time.EntryDate.of(it) }
                    )
                }
                args.stringOrNull("anniversary_month_day")?.let { text ->
                    val monthDay = Regex("""^(\d{1,2})-(\d{1,2})$""").find(text.trim())?.let { match ->
                        val month = match.groupValues[1].toInt()
                        val day = match.groupValues[2].toInt()
                        if (month in 1..12 && day in 1..31) month * 100 + day else null
                    }
                    memory = memory.copy(anniversaryMonthDay = monthDay)
                }
                memoryRepository.update(memory.copy(updatedAt = AbsoluteInstant.of(clock.now(), clock.zone())))
                return ToolOutcome("已成功更新记忆：${memory.content.take(20)}", executed = true)
            }
            is MemoryTarget.Many -> return memoryCandidatesOutcome(target.matches)
            MemoryTarget.NotFound -> return ToolOutcome("没有找到对应的记忆，可先调用 query_memory 查询后再修改。")
            MemoryTarget.MissingParam -> return ToolOutcome("缺少记忆 id 或标题关键词，无法定位要修改的记忆。")
        }
    }

    private suspend fun handleDeleteMemory(call: ChatToolCall): ToolOutcome {
        val args = call.arguments
        val category = args.stringOrNull("category")?.uppercase()
            ?.let { runCatching { MemoryCategory.valueOf(it) }.getOrNull() }
        when (val target = locateMemory(args.stringOrNull("id"), args.stringOrNull("title_keyword"), category)) {
            is MemoryTarget.One -> {
                memoryRepository.delete(target.memory.id)
                return ToolOutcome("已成功删除记忆：${target.memory.content.take(20)}", executed = true)
            }
            is MemoryTarget.Many -> return memoryCandidatesOutcome(target.matches)
            MemoryTarget.NotFound -> return ToolOutcome("没有找到对应的记忆，可先调用 query_memory 查询后再删除。")
            MemoryTarget.MissingParam -> return ToolOutcome("缺少记忆 id 或标题关键词，无法定位要删除的记忆。")
        }
    }

    private suspend fun locateTarget(id: String?, keyword: String?): EntryTarget {
        if (id != null) {
            val entry = entryRepository.getById(id) ?: return EntryTarget.NotFound
            lastCandidates = null
            return if (entry.status == EntryStatus.ACTIVE) {
                EntryTarget.One(entry)
            } else {
                EntryTarget.Archived
            }
        }
        if (keyword.isNullOrBlank()) return EntryTarget.MissingParam
        val matches = EntryLocator.match(loadEntries(), keyword)
        return when {
            matches.isEmpty() -> EntryTarget.NotFound
            matches.size == 1 -> EntryTarget.One(matches.first())
            else -> EntryTarget.Many(matches)
        }
    }

    private suspend fun locateMemory(id: String?, keyword: String?, category: MemoryCategory? = null): MemoryTarget {
        if (id != null) {
            val memory = memoryRepository.getById(id) ?: return MemoryTarget.NotFound
            return MemoryTarget.One(memory)
        }
        if (keyword.isNullOrBlank()) return MemoryTarget.MissingParam
        val matches = memoryRepository.search(keyword, category).ifEmpty {
            memoryRepository.observeAll().first().filter { m ->
                (category == null || m.category == category) &&
                    (m.title?.contains(keyword, ignoreCase = true) == true ||
                        m.content.contains(keyword, ignoreCase = true))
            }
        }
        return when {
            matches.isEmpty() -> MemoryTarget.NotFound
            matches.size == 1 -> MemoryTarget.One(matches.first())
            else -> MemoryTarget.Many(matches)
        }
    }

    private suspend fun applyUpdate(before: Entry, args: JSONObject): UpdateOutcome {
        var after = before
        val warnings = mutableListOf<String>()
        val changes = mutableListOf<String>()
        val now = clock.now()

        args.stringOrNull("category")?.uppercase()?.let { text ->
            runCatching { EntryCategory.valueOf(text) }.getOrNull()?.let {
                if (it != after.category) {
                    changes += "类别改为${it.label()}"
                    after = after.copy(category = it)
                }
            }
        }
        args.stringOrNull("title")?.let {
            if (it != after.title) {
                changes += "标题改为「$it」"
                after = after.copy(title = it)
            }
        }
        if (args.has("date")) {
            val raw = args.stringOrNull("date")
            if (raw == null) {
                if (after.date != null) {
                    changes += "清除日期"
                    after = after.copy(date = null)
                }
            } else {
                when (val parsed = TimeParser.parse(raw, now)) {
                    is TimeParseResult.Parsed -> parsed.date?.let { newDate ->
                        if (after.date?.localDate != newDate) {
                            changes += "日期改为 ${newDate.monthValue}月${newDate.dayOfMonth}日"
                            after = after.copy(date = org.example.personalagent.domain.model.time.EntryDate.of(newDate))
                        }
                    }
                    is TimeParseResult.Clarify -> warnings += "新日期「$raw」无法确定，已保留原日期；请向用户澄清。"
                    TimeParseResult.Unrecognized -> warnings += "新日期「$raw」无法识别，已保留原日期；请向用户澄清。"
                }
            }
        }
        if (args.has("time")) {
            val raw = args.stringOrNull("time")
            if (raw == null) {
                if (after.startTime != null) {
                    changes += "清除开始时刻"
                    after = after.copy(startTime = null)
                }
            } else {
                when (val parsed = TimeParser.parse(raw, now)) {
                    is TimeParseResult.Parsed -> parsed.start?.let { newStart ->
                        val newMinute = MinuteOfDay.fromLocalTime(newStart)
                        if (after.startTime != newMinute) {
                            changes += "开始改为 ${newMinute.display()}"
                            after = after.copy(startTime = newMinute)
                        }
                    }
                    is TimeParseResult.Clarify -> warnings += "新时刻「$raw」无法确定，已保留原时刻；请向用户澄清。"
                    TimeParseResult.Unrecognized -> warnings += "新时刻「$raw」无法识别，已保留原时刻；请向用户澄清。"
                }
            }
        }
        if (args.has("end_time")) {
            val raw = args.stringOrNull("end_time")
            if (raw == null) {
                if (after.endTime != null) {
                    changes += "清除结束时刻"
                    after = after.copy(endTime = null)
                }
            } else {
                when (val parsed = TimeParser.parse(raw, now)) {
                    is TimeParseResult.Parsed -> parsed.start?.let { newEnd ->
                        val newMinute = MinuteOfDay.fromLocalTime(newEnd)
                        if (after.endTime != newMinute) {
                            changes += "结束改为 ${newMinute.display()}"
                            after = after.copy(endTime = newMinute)
                        }
                    }
                    else -> warnings += "新结束时刻「$raw」无法识别，已保留原值。"
                }
            }
        }
        if (args.has("is_all_day") && !args.isNull("is_all_day")) {
            val value = args.optBoolean("is_all_day")
            if (value != after.allDay) {
                changes += if (value) "改为全天" else "取消全天"
                after = after.copy(allDay = value)
            }
        }
        listOf("location" to after.location, "attendees" to after.participants, "note" to after.note)
        args.stringOrNull("location")?.let {
            if (it != after.location) {
                changes += "地点改为「$it」"
                after = after.copy(location = it)
            }
        } ?: run {
            if (args.has("location") && args.isNull("location") && after.location != null) {
                changes += "清除地点"
                after = after.copy(location = null)
            }
        }
        args.stringOrNull("attendees")?.let {
            if (it != after.participants) {
                changes += "参与人物改为「$it」"
                after = after.copy(participants = it)
            }
        } ?: run {
            if (args.has("attendees") && args.isNull("attendees") && after.participants != null) {
                changes += "清除参与人物"
                after = after.copy(participants = null)
            }
        }
        args.stringOrNull("note")?.let {
            if (it != after.note) {
                changes += "备注更新"
                after = after.copy(note = it)
            }
        } ?: run {
            if (args.has("note") && args.isNull("note") && after.note != null) {
                changes += "清除备注"
                after = after.copy(note = null)
            }
        }
        args.stringOrNull("scope")?.uppercase()?.let { text ->
            val value = if (text == "WORK") EntryScope.WORK else EntryScope.PERSONAL
            if (value != after.scope) {
                changes += "范围改为 $text"
                after = after.copy(scope = value)
            }
        }
        args.stringOrNull("priority")?.uppercase()?.let { text ->
            val value = when (text) {
                "HIGH" -> EntryPriority.HIGH
                "LOW" -> EntryPriority.LOW
                else -> EntryPriority.NORMAL
            }
            if (value != after.priority) {
                changes += "优先级改为 $text"
                after = after.copy(priority = value)
            }
        }
        args.stringOrNull("recurrence")?.uppercase()?.let { text ->
            val value = runCatching { org.example.personalagent.domain.model.RepeatRule.valueOf(text) }
                .getOrDefault(org.example.personalagent.domain.model.RepeatRule.NONE)
            if (value != after.repeatRule) {
                changes += "重复改为 $text"
                after = after.copy(repeatRule = value)
            }
        }
        if (args.has("remind_minutes")) {
            if (args.isNull("remind_minutes")) {
                if (after.reminderEnabled) {
                    changes += "关闭提醒"
                    after = after.copy(reminderEnabled = false, remindBefore = null)
                }
            } else {
                val minutes = args.optInt("remind_minutes", -1).takeIf { it >= 0 }
                if (minutes != null && minutes != after.remindBefore?.minutes) {
                    changes += if (minutes == 0) "改为准点提醒" else "提前 $minutes 分钟提醒"
                    after = after.copy(reminderEnabled = true, remindBefore = RemindBefore(minutes))
                }
            }
        }
        if (after.category != EntryCategory.SCHEDULE && after.endTime != null) {
            after = after.copy(endTime = null)
        }
        if (!after.allDay && (after.date == null || after.startTime == null) && after.reminderEnabled) {
            after = after.copy(reminderEnabled = false, remindBefore = null, endTime = null)
        }
        return UpdateOutcome(after.copy(updatedAt = AbsoluteInstant.of(now, clock.zone())), warnings, changes)
    }

    private data class UpdateOutcome(
        val after: Entry,
        val warnings: List<String>,
        val changes: List<String>
    )

    private fun candidatesOutcome(matches: List<Entry>): ToolOutcome {
        lastCandidates = matches.map {
            CandidateSnapshot(
                id = it.id,
                category = it.category.name,
                title = it.title,
                date = it.date?.localDate?.toString(),
                time = it.startTime?.display(),
                allDay = it.allDay
            )
        }
        val list = matches.mapIndexed { index, entry ->
            "${index + 1}. (id=${entry.id}) ${entryLine(entry)}"
        }.joinToString("\n")
        return ToolOutcome(
            "找到 ${matches.size} 个匹配事项，请用自然语言列出候选让用户选择要操作哪一个" +
                "（用户回复序号后，用对应 id 再次调用）：\n$list"
        )
    }

    private fun memoryCandidatesOutcome(matches: List<Memory>): ToolOutcome {
        val list = matches.mapIndexed { index, memory ->
            val head = memory.title?.let { "$it：" } ?: ""
            "${index + 1}. (id=${memory.id}) [${memory.category.label()}] $head${memory.content}"
        }.joinToString("\n")
        return ToolOutcome(
            "找到 ${matches.size} 条匹配记忆，请列出让用户选择要操作哪一条（用户回复序号后，用对应 id 再次调用）：\n$list"
        )
    }

    private suspend fun createBlockReason(draft: PendingDraft): String? {
        if (draft !is PendingDraft.CreateEntry) return null
        val fingerprint = EntryFingerprint.of(draft.entry)
        if (rejectedFingerprintRepository.contains(fingerprint)) {
            return "这次创建已被取消，未生效；请如实告知用户操作已取消。"
        }
        val existing = loadEntries().firstOrNull {
            it.status == EntryStatus.ACTIVE && EntryFingerprint.of(it) == fingerprint
        }
        if (existing != null) {
            return "「${existing.title}」已存在，未重复创建。"
        }
        return null
    }

    private fun todoTimeFollowup(entry: Entry): String =
        if (entry.category == EntryCategory.TODO && entry.startTime == null && entry.endTime == null) {
            "\n该待办没有安排具体时刻。请在回复中追问用户一次想安排在何时；用户若表示不需要时间，就保持待办状态。"
        } else {
            ""
        }

    private suspend fun recordRejections(drafts: List<PendingDraft>) {
        drafts.filterIsInstance<PendingDraft.CreateEntry>().forEach { draft ->
            rejectedFingerprintRepository.add(
                RejectedFingerprint(
                    fingerprint = EntryFingerprint.of(draft.entry),
                    createdAt = AbsoluteInstant.of(clock.now(), clock.zone())
                )
            )
        }
    }

    private fun needsGuard(userText: String, reply: String): Boolean =
        creationIntentRegex.containsMatchIn(userText) && promiseToneRegex.containsMatchIn(reply)

    private fun needsImageGuard(ctx: RoundContext, userText: String, reply: String): Boolean =
        ctx.sourceImageUri != null &&
            !ctx.executed &&
            creationIntentRegex.containsMatchIn(userText) &&
            reply.trim().length <= IMAGE_GUARD_MAX_REPLY_LENGTH

    private fun buildImageGuardInstruction(): String =
        "系统自动校验：本轮用户发送了图片并要求处理图片内容，但你上一轮只回复了极短内容，没有调用任何工具。" +
            "请重新阅读用户消息中的【图片内容】：如果是表格或课表，按行逐条并发调用 create_entry；" +
            "如果内容明显不完整或大量标注“看不清”，明确告诉用户哪部分无法识别，请其重发更清晰的图片或分两张发送；" +
            "不得只回复“图片”“收到”这类无意义内容。最后调用 submit_reply 提交。"

    private fun weekdayName(now: LocalDateTime): String = weekday(now.toLocalDate())

    private fun buildGuardInstruction(): String {
        val now = clock.now()
        val today = now.toLocalDate()
        val weekday = weekdayName(now)
        return "系统自动校验：你上一条回复没有调用任何工具，但用户消息可能包含需要落库的事项或提醒。" +
            "现在时间是 $today（$weekday）${now.format(TIME_FORMATTER)}。" +
            "请立即重新判断：如果用户确实要创建、修改事项或设置提醒，必须马上调用对应工具，按当前时间重新换算相对时间，" +
            "不得再只口头答应；如果确认只是闲聊咨询，直接给出最终回答。然后调用 submit_reply 提交。"
    }

    private suspend fun appendAssistant(
        text: String,
        traces: List<ChatToolTrace> = emptyList(),
        priorTrace: String? = null
    ) {
        messageRepository.append(
            Message(
                id = Ulid.newId(),
                role = MessageRole.ASSISTANT,
                text = text,
                trace = traceSummary(traces, priorTrace),
                createdAt = now()
            )
        )
    }

    private fun traceSummary(traces: List<ChatToolTrace>, priorTrace: String? = null): String? {
        val visible = traces.filterNot { it.name == AgentTools.SUBMIT_REPLY }
        val current = visible.joinToString("；") { trace ->
            val flag = when {
                trace.deferred -> "弹卡待确认"
                trace.executed -> "已执行"
                else -> "未执行"
            }
            val args = trace.arguments.replace('\n', ' ').take(80)
            val result = trace.result.replace('\n', ' ').take(60)
            if (result.isBlank()) {
                "${trace.name}($args)→$flag"
            } else {
                "${trace.name}($args)→$result"
            }
        }
        return listOfNotNull(priorTrace?.takeIf { it.isNotBlank() }, current.takeIf { it.isNotBlank() })
            .joinToString("；")
            .take(600)
            .ifBlank { null }
    }

    private fun fail(message: String, retryable: Boolean) {
        _state.update { it.copy(transientError = message, canRetry = retryable) }
    }

    private fun repairToolResponses(messages: MutableList<ChatMessage>) {
        val lastAssistantIndex = messages.indexOfLast { it.role == "assistant" && it.toolCalls.isNotEmpty() }
        if (lastAssistantIndex < 0) return
        val answered = messages.subList(lastAssistantIndex + 1, messages.size)
            .filter { it.role == "tool" }
            .mapNotNull { it.toolCallId }
            .toSet()
        messages[lastAssistantIndex].toolCalls.forEach { call ->
            if (call.id !in answered) {
                messages += ChatMessage.tool(call.id, TOOL_INTERRUPTED_TEXT)
            }
        }
    }

    private fun clarifyOutcome(reason: ClarifyReason): ToolOutcome =
        ToolOutcome("未创建：${clarifyText(reason)}，请先用自然语言向用户澄清，再调用工具。")

    private fun clarifyText(reason: ClarifyReason): String = when (reason) {
        ClarifyReason.INVALID_DATE -> "这个日期不存在"
        ClarifyReason.CHINESE_NUMERAL_TIME -> "时刻用了中文数字（如“三点”），需要用户确认具体时刻与日期"
        ClarifyReason.RELATIVE_WEEK_MONTH -> "相对周/月的说法需要给出明确日期"
        ClarifyReason.INVALID_TIME -> "时刻超出合法范围"
        ClarifyReason.MISSING_CLOCK -> "缺少具体时刻"
    }

    private fun reminderSuffix(entry: Entry): String = buildString {
        if (entry.allDay) {
            entry.date?.localDate?.let { append("（$it 全天）") }
        } else if (entry.date != null && entry.startTime != null) {
            val end = entry.endTime?.display()?.let { "-$it" } ?: ""
            append("（${entry.date.localDate} ${entry.startTime.display()}$end）")
        }
        if (entry.reminderEnabled) {
            val minutes = entry.remindBefore?.minutes ?: 0
            append(
                when {
                    minutes == 0 -> "，将准时提醒"
                    minutes >= 60 && minutes % 60 == 0 -> "，提前${minutes / 60}小时提醒"
                    else -> "，提前$minutes 分钟提醒"
                }
            )
        }
    }

    private fun formatPlan(plan: DayPlan): String {
        val header = "${plan.date.localDate}（${weekday(plan.date.localDate)}）"
        if (plan.isEmpty) return "$header 没有安排。"
        return buildString {
        append(header)
        if (plan.allDay.isNotEmpty()) {
            append("\n全天：")
            plan.allDay.forEach { append("\n- (id=${it.id}) ${it.title}（${it.category.label()}）") }
        }
        if (plan.timed.isNotEmpty()) {
            append("\n定时事项：")
            plan.timed.forEach { entry ->
                val time = entry.startTime?.display() ?: ""
                val end = entry.endTime?.display()?.let { "-$it" } ?: ""
                val location = entry.location?.let { "，地点：$it" } ?: ""
                append("\n- (id=${entry.id}) $time$end ${entry.title}（${entry.category.label()}$location）")
            }
        }
        if (plan.untimed.isNotEmpty()) {
            append("\n无时刻事项：")
            plan.untimed.forEach { append("\n- (id=${it.id}) ${it.title}（${it.category.label()}）") }
        }
        append("\n以上事项中的 id 可用于后续修改/取消/删除操作，不要展示给用户。")
        }
    }

    private fun weekday(date: LocalDate): String = when (date.dayOfWeek.value) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        else -> "周日"
    }

    private fun entryLine(entry: Entry): String = buildString {
        append("(id=${entry.id}) [${entry.category.label()}] ")
        append(entry.date?.localDate?.toString() ?: "无日期")
        if (!entry.allDay && entry.startTime != null) {
            append(" ${entry.startTime.display()}")
            entry.endTime?.let { append("-${it.display()}") }
        }
        if (entry.allDay) append("（全天）")
        append(" ${entry.title}")
        entry.location?.takeIf { it.isNotBlank() }?.let { append(" @$it") }
    }

    private fun entryOrder(): Comparator<Entry> =
        compareBy<Entry> { it.date?.epochDay ?: Long.MAX_VALUE }
            .thenBy { it.startTime?.value ?: Int.MAX_VALUE }

    private suspend fun loadEntries(): List<Entry> = entryRepository.observeAll().first()
    private suspend fun loadMemories(): List<Memory> = memoryRepository.observeAll().first()

    private fun now(): AbsoluteInstant = AbsoluteInstant.of(clock.now(), clock.zone())

    private fun parseCategory(raw: String): EntryCategory = when (raw.uppercase()) {
        "TODO" -> EntryCategory.TODO
        "PLAN" -> EntryCategory.PLAN
        "WISH" -> EntryCategory.WISH
        else -> EntryCategory.SCHEDULE
    }

    private fun parseScope(args: JSONObject): EntryScope =
        if (args.optString("scope").uppercase() == "WORK") EntryScope.WORK else EntryScope.PERSONAL

    private fun parsePriority(args: JSONObject): EntryPriority = when (args.optString("priority").uppercase()) {
        "HIGH" -> EntryPriority.HIGH
        "LOW" -> EntryPriority.LOW
        else -> EntryPriority.NORMAL
    }

    private fun parseRecurrence(args: JSONObject): org.example.personalagent.domain.model.RepeatRule =
        when (args.optString("recurrence").uppercase()) {
            "DAILY" -> org.example.personalagent.domain.model.RepeatRule.DAILY
            "WEEKLY" -> org.example.personalagent.domain.model.RepeatRule.WEEKLY
            "MONTHLY" -> org.example.personalagent.domain.model.RepeatRule.MONTHLY
            "YEARLY" -> org.example.personalagent.domain.model.RepeatRule.YEARLY
            else -> org.example.personalagent.domain.model.RepeatRule.NONE
        }

    private fun parseMemoryCategory(args: JSONObject): MemoryCategory =
        when (args.optString("category").uppercase()) {
            "CONTACT" -> MemoryCategory.CONTACT
            "ANNIVERSARY" -> MemoryCategory.ANNIVERSARY
            "NOTE" -> MemoryCategory.NOTE
            else -> MemoryCategory.PROFILE
        }

    private fun parseMinute(text: String?): MinuteOfDay? {
        if (text.isNullOrBlank()) return null
        val parsed = TimeParser.parse(text, clock.now()) as? TimeParseResult.Parsed ?: return null
        return parsed.start?.let { MinuteOfDay.fromLocalTime(it) }
    }

    private fun startDebugLog(
        messages: List<ChatMessage>,
        outcome: ChatCompletionOutcome,
        durationMillis: Long
    ): String {
        val id = Ulid.newId()
        _debugLogs.update { current ->
            (
                current + ChatDebugLog(
                    id = id,
                    timestampMillis = System.currentTimeMillis(),
                    requestMessages = messages.toList(),
                    rawResponse = rawAssistantJson(outcome.rawAssistant),
                    finishKind = if (outcome.success) DebugFinishKind.TOOLS else DebugFinishKind.ERROR,
                    durationMillis = durationMillis,
                    errorMessage = outcome.errorMessage
                )
                ).takeLast(DEBUG_LOG_LIMIT)
        }
        return id
    }

    private fun finishDebugLog(logId: String, traces: List<ChatToolTrace>, finishKind: String) {
        _debugLogs.update { current ->
            current.map { log ->
                if (log.id == logId) {
                    log.copy(toolTraces = traces, finishKind = finishKind)
                } else {
                    log
                }
            }
        }
    }

    private fun markLogInterrupted(logId: String) {
        _debugLogs.update { current ->
            current.map { log ->
                if (log.id == logId && log.finishKind == DebugFinishKind.TOOLS) {
                    log.copy(finishKind = DebugFinishKind.INTERRUPTED)
                } else {
                    log
                }
            }
        }
    }

    private fun rawAssistantJson(message: ChatMessage?): String? {
        if (message == null) return null
        return try {
            val json = JSONObject().put("role", message.role)
            message.content?.let { json.put("content", it) }
            if (message.toolCalls.isNotEmpty()) {
                val calls = JSONArray()
                message.toolCalls.forEach { call ->
                    calls.put(
                        JSONObject()
                            .put("id", call.id)
                            .put("type", "function")
                            .put(
                                "function",
                                JSONObject()
                                    .put("name", call.name)
                                    .put("arguments", call.arguments.toString())
                            )
                    )
                }
                json.put("tool_calls", calls)
            }
            json.toString(2)
        } catch (e: Exception) {
            null
        }
    }

    private fun JSONObject.stringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).trim().takeIf { it.isNotEmpty() } else null

    private fun JSONObject.intOrNull(key: String): Int? =
        if (has(key) && !isNull(key)) {
            when (val value = opt(key)) {
                is Number -> value.toInt()
                is String -> value.trim().toIntOrNull()
                else -> null
            }
        } else {
            null
        }

    private val ModelErrorCategory?.isRetryable: Boolean
        get() = when (this) {
            null -> true
            ModelErrorCategory.AUTH, ModelErrorCategory.INVALID_CONFIG -> false
            else -> true
        }

    private sealed interface EntryTarget {
        data class One(val entry: Entry) : EntryTarget
        data class Many(val matches: List<Entry>) : EntryTarget
        object Archived : EntryTarget
        object NotFound : EntryTarget
        object MissingParam : EntryTarget
    }

    private sealed interface MemoryTarget {
        data class One(val memory: Memory) : MemoryTarget
        data class Many(val matches: List<Memory>) : MemoryTarget
        object NotFound : MemoryTarget
        object MissingParam : MemoryTarget
    }

    private companion object {
        const val MAX_ROUNDS = 16
        const val MESSAGE_LIMIT = 100
        const val HISTORY_LIMIT = 20
        const val DEBUG_LOG_LIMIT = 50
        const val SKIPPED_TEXT = "用户在确认卡片上没有勾选这条，未执行。请在回复中如实说明该条未执行。"
        const val REJECTED_TEXT = "用户在确认卡片上放弃了这条操作，没有执行。严禁再次调用同一工具或换种说法重试；" +
            "请直接告诉用户这次操作已取消、没有生效，绝不能说已经完成/已经创建/已经修改。"
        const val REJECTED_INTERCEPT_TEXT =
            "系统拦截：用户刚刚已在确认卡片上明确拒绝了这次操作，操作没有执行，数据没有任何变化。" +
                "严禁再次调用同一工具或换种说法重试；请直接告知用户操作已取消、没有生效。"
        const val GUARD_FAIL_TEXT =
            "这次操作没有实际执行成功。请重新告诉我具体要做什么（例如：明天下午三点提醒我开会）。"
        const val IMAGE_GUARD_FAIL_TEXT =
            "图片里的内容我没能完整识别。请把课表或表格放大后重新发一张，或者分成两张发送。"
        const val IMAGE_GUARD_MAX_REPLY_LENGTH = 8
        const val CLAIM_CORRECTION =
            "系统校验：本轮没有任何成功执行结果，claim 不能填 EXECUTED。" +
                "请如实说明操作未执行，然后用 claim=NOT_EXECUTED 重新调用 submit_reply。"
        const val MIXED_SUBMIT_TEXT =
            "系统校验：submit_reply 不能与其他工具在同一响应里并发调用。" +
                "请先完成其余工具调用并等待结果，最后再单独调用 submit_reply 提交最终回复。"
        const val EMPTY_SUBMIT_TEXT =
            "系统校验：submit_reply 的 text 不能为空；请填写给用户的自然语言回复后重新调用。"
        const val TOOL_INTERRUPTED_TEXT =
            "该工具调用被系统中断，未执行；请根据实际结果决定下一步，不要假设已成功。"
        const val ARCHIVED_TEXT = "该事项已完成或已取消（归档只读），不能修改或删除；可提示用户在日程页归档中恢复。"
        const val NOT_FOUND_TEXT = "没有找到对应的有效事项，可先调用 query_entries 查询。"
        const val MISSING_PARAM_TEXT = "缺少事项 id 或标题关键词，无法定位目标事项。"
        val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val creationIntentRegex = Regex(
            "提醒|通知|闹钟|叫醒|叫我|别忘了|别忘记|日程|安排|待办|备忘|创建|建立|建一|建个|" +
                "记一下|记一条|记下|帮我记|开会|会议|截止|明天|后天|大后天|周[一二三四五六日天]"
        )
        val promiseToneRegex = Regex(
            "好的|没问题|放心|已经|已帮|帮你|已将|已删|已改|已设|已为|已把|已取消|已删除|已修改|已创建|已安排|已完成|已记录|已记下|" +
                "记下|安排|到时候|准时|提醒你|通知你|搞定|这就"
        )
    }
}