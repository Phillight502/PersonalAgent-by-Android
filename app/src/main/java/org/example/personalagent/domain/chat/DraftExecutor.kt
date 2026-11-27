package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.AuditActor
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.label
import org.example.personalagent.domain.repository.EntryRepository
import org.example.personalagent.domain.repository.MemoryRepository

enum class ExecuteStatus {
    EXECUTED,
    NOT_EXECUTED,
    ALREADY_EXISTS,
    INVALID
}

data class ExecuteResult(
    val status: ExecuteStatus,
    val message: String,
    val draftId: String,
    val createdEntry: Entry? = null
) {
    val success: Boolean get() = status == ExecuteStatus.EXECUTED
}

class DraftExecutor(
    private val entryRepository: EntryRepository,
    private val memoryRepository: MemoryRepository
) {
    suspend fun execute(draft: PendingDraft): ExecuteResult = try {
        when (draft) {
            is PendingDraft.CreateEntry -> {
                entryRepository.create(draft.entry, AuditActor.ASSISTANT)
                ExecuteResult(
                    status = ExecuteStatus.EXECUTED,
                    message = "已创建${draft.entry.category.label()}「${draft.entry.title}」。",
                    draftId = draft.id,
                    createdEntry = draft.entry
                )
            }
            is PendingDraft.UpdateEntry -> {
                entryRepository.update(draft.after, AuditActor.ASSISTANT)
                ExecuteResult(
                    status = ExecuteStatus.EXECUTED,
                    message = "已修改「${draft.before.title}」：${draft.changes.joinToString("；")}。",
                    draftId = draft.id
                )
            }
            is PendingDraft.CancelEntry -> {
                entryRepository.setStatus(draft.entry.id, EntryStatus.CANCELLED, AuditActor.ASSISTANT)
                ExecuteResult(
                    status = ExecuteStatus.EXECUTED,
                    message = "已取消「${draft.entry.title}」，可在归档中恢复。",
                    draftId = draft.id
                )
            }
            is PendingDraft.DeleteEntry -> {
                entryRepository.delete(draft.entry.id, AuditActor.ASSISTANT)
                ExecuteResult(
                    status = ExecuteStatus.EXECUTED,
                    message = "已删除「${draft.entry.title}」，不可恢复。",
                    draftId = draft.id
                )
            }
            is PendingDraft.CreateMemory -> {
                memoryRepository.create(draft.memory)
                ExecuteResult(
                    status = ExecuteStatus.EXECUTED,
                    message = "已记住：${draft.memory.content}",
                    draftId = draft.id
                )
            }
        }
    } catch (e: Exception) {
        ExecuteResult(
            status = ExecuteStatus.INVALID,
            message = "操作失败：${e.message ?: "未知错误"}",
            draftId = draft.id
        )
    }

    fun untimedTodoOf(entry: Entry): Boolean =
        entry.category == EntryCategory.TODO && entry.startTime == null
}