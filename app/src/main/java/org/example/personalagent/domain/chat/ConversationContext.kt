package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.Entry

data class FrozenDraftCard(
    val id: String,
    val drafts: List<PendingDraft>,
    val selectedIds: Set<String>,
    val anchorIndex: Int,
    val locked: Boolean = true
)

data class CandidateSnapshot(
    val id: String,
    val category: String,
    val title: String,
    val date: String?,
    val time: String?,
    val allDay: Boolean
)