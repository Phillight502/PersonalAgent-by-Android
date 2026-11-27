package org.example.personalagent.domain.model

import org.example.personalagent.domain.model.time.AbsoluteInstant

data class AuditLog(
    val id: Long = 0,
    val actor: AuditActor,
    val action: AuditAction,
    val objectType: AuditObjectType = AuditObjectType.ENTRY,
    val objectId: String? = null,
    val summary: String? = null,
    val diff: String? = null,
    val createdAt: AbsoluteInstant
) {
    init {
        require(id >= 0) { "audit log id must not be negative" }
    }
}