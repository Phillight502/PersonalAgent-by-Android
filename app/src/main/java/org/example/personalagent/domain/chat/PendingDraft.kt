package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.Memory
import org.example.personalagent.domain.model.display
import org.example.personalagent.domain.model.label
import java.time.format.DateTimeFormatter

enum class DraftKind {
    CREATE,
    UPDATE,
    CANCEL,
    DELETE,
    MEMORY
}

sealed interface PendingDraft {
    val id: String
    val toolCallId: String
    val kind: DraftKind
    val destructive: Boolean
    val headline: String
    val details: String

    data class CreateEntry(
        override val toolCallId: String,
        val entry: Entry
    ) : PendingDraft {
        override val id: String get() = "create-${entry.id}"
        override val kind: DraftKind get() = DraftKind.CREATE
        override val destructive: Boolean get() = false
        override val headline: String get() = "新建${entry.category.label()}「${entry.title}」"
        override val details: String get() = buildList {
            add(entryTimeText(entry))
            entry.location?.let { add("地点：$it") }
            entry.participants?.let { add("参与：$it") }
            if (entry.repeatRule.name != "NONE") add("重复：${entry.repeatRule.label()}")
            add(
                if (entry.reminderEnabled) {
                    val minutes = entry.remindBefore?.minutes ?: 0
                    if (minutes == 0) "提醒：准点" else "提醒：提前 $minutes 分钟"
                } else {
                    "提醒：关闭"
                }
            )
        }.joinToString(" · ")
    }

    data class UpdateEntry(
        override val toolCallId: String,
        val before: Entry,
        val after: Entry,
        val changes: List<String>
    ) : PendingDraft {
        override val id: String get() = "update-${before.id}"
        override val kind: DraftKind get() = DraftKind.UPDATE
        override val destructive: Boolean get() = false
        override val headline: String get() = "修改「${before.title}」"
        override val details: String get() = changes.joinToString("；")
    }

    data class CancelEntry(
        override val toolCallId: String,
        val entry: Entry
    ) : PendingDraft {
        override val id: String get() = "cancel-${entry.id}"
        override val kind: DraftKind get() = DraftKind.CANCEL
        override val destructive: Boolean get() = false
        override val headline: String get() = "取消「${entry.title}」"
        override val details: String get() = "归档、可恢复；不删除条目记录。"
    }

    data class DeleteEntry(
        override val toolCallId: String,
        val entry: Entry
    ) : PendingDraft {
        override val id: String get() = "delete-${entry.id}"
        override val kind: DraftKind get() = DraftKind.DELETE
        override val destructive: Boolean get() = true
        override val headline: String get() = "删除「${entry.title}」"
        override val details: String get() = "永久移除、不可恢复；需要再次确认。"
    }

    data class CreateMemory(
        override val toolCallId: String,
        val memory: Memory
    ) : PendingDraft {
        override val id: String get() = "memory-${memory.id}"
        override val kind: DraftKind get() = DraftKind.MEMORY
        override val destructive: Boolean get() = false
        override val headline: String get() =
            "记住${memory.category.label()}「${memory.title ?: memory.content.take(12)}」"
        override val details: String get() = memory.content
    }
}

private fun entryTimeText(entry: Entry): String {
    val date = entry.date?.localDate?.format(DateTimeFormatter.ofPattern("MM-dd")) ?: "无日期"
    if (entry.allDay) return "$date 全天"
    val start = entry.startTime?.display() ?: "时间待定"
    val end = entry.endTime?.display()
    return if (end == null) "$date $start" else "$date $start-$end"
}