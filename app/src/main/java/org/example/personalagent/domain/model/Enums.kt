package org.example.personalagent.domain.model

enum class EntryCategory {
    SCHEDULE,
    TODO,
    PLAN,
    WISH
}

enum class EntryStatus {
    ACTIVE,
    COMPLETED,
    CANCELLED
}

enum class EntryPriority {
    LOW,
    NORMAL,
    HIGH
}

enum class EntryScope {
    WORK,
    PERSONAL
}

enum class EntrySource {
    MANUAL,
    CONVERSATION_TEXT,
    CONVERSATION_IMAGE
}

enum class RepeatRule {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY
}

enum class MessageRole {
    USER,
    ASSISTANT
}

enum class AttachmentKind {
    IMAGE,
    TABLE
}

enum class MemoryCategory {
    PROFILE,
    CONTACT,
    ANNIVERSARY,
    NOTE
}

enum class AuditActor {
    USER,
    ASSISTANT,
    SYSTEM
}

enum class AuditAction {
    CREATE,
    UPDATE,
    COMPLETE,
    CANCEL,
    DELETE,
    RESTORE,
    CLEAR,
    IMPORT
}

enum class AuditObjectType {
    ENTRY
}