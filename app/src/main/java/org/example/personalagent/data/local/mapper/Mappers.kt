package org.example.personalagent.data.local.mapper

import org.example.personalagent.data.local.entity.AuditLogEntity
import org.example.personalagent.data.local.entity.EntryEntity
import org.example.personalagent.data.local.entity.MemoryEntity
import org.example.personalagent.data.local.entity.MessageEntity
import org.example.personalagent.data.local.entity.RejectedFingerprintEntity
import org.example.personalagent.domain.model.AuditActor
import org.example.personalagent.domain.model.AuditAction
import org.example.personalagent.domain.model.AuditLog
import org.example.personalagent.domain.model.AttachmentKind
import org.example.personalagent.domain.model.AuditObjectType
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
import org.example.personalagent.domain.model.RepeatRule
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.domain.model.time.RemindBefore

fun EntryEntity.toDomain(): Entry = Entry(
    id = id,
    category = EntryCategory.valueOf(category),
    title = title,
    note = note,
    date = dateEpochDay?.let { EntryDate.ofEpochDay(it) },
    startTime = startMinute?.let { MinuteOfDay(it) },
    endTime = endMinute?.let { MinuteOfDay(it) },
    allDay = allDay,
    location = location,
    participants = participants,
    scope = EntryScope.valueOf(scope),
    priority = EntryPriority.valueOf(priority),
    repeatRule = RepeatRule.valueOf(repeatRule),
    reminderEnabled = reminderEnabled,
    remindBefore = remindBeforeMinutes?.let { RemindBefore(it) },
    status = EntryStatus.valueOf(status),
    source = EntrySource.valueOf(source),
    sourceImageUri = sourceImageUri,
    createdAt = AbsoluteInstant(createdAtEpochMillis),
    updatedAt = AbsoluteInstant(updatedAtEpochMillis),
    completedAt = completedAtEpochMillis?.let { AbsoluteInstant(it) }
)

fun Entry.toEntity(): EntryEntity = EntryEntity(
    id = id,
    category = category.name,
    title = title,
    note = note,
    dateEpochDay = date?.epochDay,
    startMinute = startTime?.value,
    endMinute = endTime?.value,
    allDay = allDay,
    location = location,
    participants = participants,
    scope = scope.name,
    priority = priority.name,
    repeatRule = repeatRule.name,
    reminderEnabled = reminderEnabled,
    remindBeforeMinutes = remindBefore?.minutes,
    status = status.name,
    source = source.name,
    sourceImageUri = sourceImageUri,
    createdAtEpochMillis = createdAt.epochMillis,
    updatedAtEpochMillis = updatedAt.epochMillis,
    completedAtEpochMillis = completedAt?.epochMillis
)

fun MessageEntity.toDomain(): Message = Message(
    id = id,
    role = MessageRole.valueOf(role),
    text = text,
    imageUri = imageUri,
    attachmentKind = attachmentKind?.let { AttachmentKind.valueOf(it) },
    attachmentUri = attachmentUri,
    attachmentName = attachmentName,
    attachmentDigest = attachmentDigest,
    trace = trace,
    createdAt = AbsoluteInstant(createdAtEpochMillis)
)

fun Message.toEntity(): MessageEntity = MessageEntity(
    id = id,
    role = role.name,
    text = text,
    imageUri = imageUri,
    attachmentKind = attachmentKind?.name,
    attachmentUri = attachmentUri,
    attachmentName = attachmentName,
    attachmentDigest = attachmentDigest,
    trace = trace,
    createdAtEpochMillis = createdAt.epochMillis
)

fun MemoryEntity.toDomain(): Memory = Memory(
    id = id,
    category = MemoryCategory.valueOf(category),
    title = title,
    content = content,
    anniversaryDate = anniversaryEpochDay?.let { EntryDate.ofEpochDay(it) },
    anniversaryMonthDay = anniversaryMonthDay,
    createdAt = AbsoluteInstant(createdAtEpochMillis),
    updatedAt = AbsoluteInstant(updatedAtEpochMillis)
)

fun Memory.toEntity(): MemoryEntity = MemoryEntity(
    id = id,
    category = category.name,
    title = title,
    content = content,
    anniversaryEpochDay = anniversaryDate?.epochDay,
    anniversaryMonthDay = anniversaryMonthDay,
    createdAtEpochMillis = createdAt.epochMillis,
    updatedAtEpochMillis = updatedAt.epochMillis
)

fun AuditLogEntity.toDomain(): AuditLog = AuditLog(
    id = id,
    actor = AuditActor.valueOf(actor),
    action = AuditAction.valueOf(action),
    objectType = AuditObjectType.valueOf(objectType),
    objectId = objectId,
    summary = summary,
    diff = diff,
    createdAt = AbsoluteInstant(createdAtEpochMillis)
)

fun AuditLog.toEntity(): AuditLogEntity = AuditLogEntity(
    id = id,
    actor = actor.name,
    action = action.name,
    objectType = objectType.name,
    objectId = objectId,
    summary = summary,
    diff = diff,
    createdAtEpochMillis = createdAt.epochMillis
)

fun RejectedFingerprintEntity.toDomain(): RejectedFingerprint = RejectedFingerprint(
    fingerprint = fingerprint,
    createdAt = AbsoluteInstant(createdAtEpochMillis)
)

fun RejectedFingerprint.toEntity(): RejectedFingerprintEntity = RejectedFingerprintEntity(
    fingerprint = fingerprint,
    createdAtEpochMillis = createdAt.epochMillis
)