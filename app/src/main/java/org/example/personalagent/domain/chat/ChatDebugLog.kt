package org.example.personalagent.domain.chat

data class ChatToolTrace(
    val name: String,
    val arguments: String,
    val result: String,
    val deferred: Boolean = false,
    val executed: Boolean = false
)

data class ChatDebugLog(
    val id: String,
    val timestampMillis: Long,
    val requestMessages: List<ChatMessage>,
    val rawResponse: String? = null,
    val toolTraces: List<ChatToolTrace> = emptyList(),
    val finishKind: String = DebugFinishKind.TOOLS,
    val durationMillis: Long,
    val errorMessage: String? = null
)

object DebugFinishKind {
    const val REPLY = "REPLY"
    const val TOOLS = "TOOLS"
    const val DEFER = "DEFER"
    const val GUARD = "GUARD"
    const val GUARD_FAIL = "GUARD_FAIL"
    const val CLAIM_CORRECTED = "CLAIM_CORRECTED"
    const val MIXED_SUBMIT = "MIXED_SUBMIT"
    const val EMPTY_SUBMIT = "EMPTY_SUBMIT"
    const val EMPTY_RETRY = "EMPTY_RETRY"
    const val EMPTY_FAIL = "EMPTY_FAIL"
    const val MAX_ROUNDS = "MAX_ROUNDS"
    const val INTERRUPTED = "INTERRUPTED"
    const val ERROR = "ERROR"
}