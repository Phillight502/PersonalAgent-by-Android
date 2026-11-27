package org.example.personalagent.domain.audit

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.display
import org.example.personalagent.domain.model.label
import org.example.personalagent.domain.model.time.MinuteOfDay

object EntryChangeDescriber {
    fun createSummary(entry: Entry): String = "创建条目：${entry.title}"

    fun updateDiff(before: Entry, after: Entry): String? {
        val changes = mutableListOf<String>()

        fun add(label: String, oldValue: Any?, newValue: Any?) {
            if (oldValue != newValue) {
                changes += "$label: ${display(oldValue)} -> ${display(newValue)}"
            }
        }

        add("标题", before.title, after.title)
        add("类别", before.category.label(), after.category.label())
        add("日期", before.date?.localDate?.toString(), after.date?.localDate?.toString())
        add("开始", before.startTime?.display(), after.startTime?.display())
        add("结束", before.endTime?.display(), after.endTime?.display())
        add("全天", before.allDay, after.allDay)
        add("地点", before.location, after.location)
        add("参与人物", before.participants, after.participants)
        add("范围", before.scope.label(), after.scope.label())
        add("优先级", before.priority.label(), after.priority.label())
        add("重复", before.repeatRule.label(), after.repeatRule.label())
        add("提醒", before.reminderEnabled, after.reminderEnabled)
        add("提前量", before.remindBefore?.minutes, after.remindBefore?.minutes)
        add("备注", before.note, after.note)

        return if (changes.isEmpty()) null else changes.joinToString("; ")
    }

    private fun display(value: Any?): String = when (value) {
        null -> "空"
        is Boolean -> if (value) "是" else "否"
        is MinuteOfDay -> value.display()
        else -> value.toString()
    }
}