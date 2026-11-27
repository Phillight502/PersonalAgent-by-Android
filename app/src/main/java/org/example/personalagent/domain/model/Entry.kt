package org.example.personalagent.domain.model

import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.model.time.RemindBefore
import java.time.Instant
import java.time.ZoneId

data class Entry(
    val id: String,
    val category: EntryCategory,
    val title: String,
    val note: String? = null,
    val date: EntryDate? = null,
    val startTime: MinuteOfDay? = null,
    val endTime: MinuteOfDay? = null,
    val allDay: Boolean = false,
    val location: String? = null,
    val participants: String? = null,
    val scope: EntryScope = EntryScope.PERSONAL,
    val priority: EntryPriority = EntryPriority.NORMAL,
    val repeatRule: RepeatRule = RepeatRule.NONE,
    val reminderEnabled: Boolean = false,
    val remindBefore: RemindBefore? = null,
    val status: EntryStatus = EntryStatus.ACTIVE,
    val source: EntrySource = EntrySource.MANUAL,
    val sourceImageUri: String? = null,
    val createdAt: AbsoluteInstant,
    val updatedAt: AbsoluteInstant,
    val completedAt: AbsoluteInstant? = null
) {
    init {
        require(id.isNotBlank()) { "entry id must not be blank" }
        require(title.isNotBlank()) { "entry title must not be blank" }
        require(status != EntryStatus.COMPLETED || completedAt != null) {
            "completed entry requires a completion time"
        }
        require(status == EntryStatus.COMPLETED || completedAt == null) {
            "completion time only exists for a completed entry"
        }
    }

    val isArchived: Boolean
        get() = status != EntryStatus.ACTIVE

    val occupiesTimeSlot: Boolean
        get() = category == EntryCategory.SCHEDULE && !allDay && date != null && startTime != null

    val isRemindable: Boolean
        get() = status == EntryStatus.ACTIVE && reminderEnabled && !allDay && date != null && startTime != null

    fun startInstant(zone: ZoneId): Instant? {
        val day = date ?: return null
        val start = startTime ?: return null
        return day.startInstant(start, zone)
    }

    fun endInstant(zone: ZoneId): Instant? {
        val day = date ?: return null
        val end = endTime ?: return null
        val start = startTime
        val endDateTime = day.localDate.atTime(end.toLocalTime())
        val adjusted = if (start != null && end.value < start.value) {
            endDateTime.plusDays(1)
        } else {
            endDateTime
        }
        return adjusted.atZone(zone).toInstant()
    }

    fun requireActive() {
        require(status == EntryStatus.ACTIVE) { "archived entry is read-only" }
    }
}