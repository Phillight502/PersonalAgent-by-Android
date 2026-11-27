package org.example.personalagent.domain.repository

import org.example.personalagent.domain.model.Entry

interface ReminderGateway {
    suspend fun sync(entry: Entry)
    suspend fun remove(entryId: String)
    suspend fun rescheduleAll(entries: List<Entry>)
    suspend fun cancelAll()
}