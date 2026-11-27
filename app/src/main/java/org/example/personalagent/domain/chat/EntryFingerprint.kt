package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.Entry

object EntryFingerprint {
    fun of(entry: Entry): String = buildString {
        append(entry.category.name)
        append('|')
        append(entry.title.trim().replace(Regex("""\s+"""), " ").lowercase())
        append('|')
        append(entry.date?.epochDay?.toString() ?: "-")
        append('|')
        append(entry.startTime?.value?.toString() ?: "-")
        append('|')
        append(if (entry.allDay) "1" else "0")
    }
}