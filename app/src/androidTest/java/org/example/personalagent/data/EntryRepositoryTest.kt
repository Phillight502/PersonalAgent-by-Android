package org.example.personalagent.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.example.personalagent.data.local.PersonalAgentDatabase
import org.example.personalagent.data.repository.AuditLogRepositoryImpl
import org.example.personalagent.data.repository.EntryRepositoryImpl
import org.example.personalagent.domain.model.AuditAction
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.platform.clock.FixedClockProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class EntryRepositoryTest {
    private lateinit var database: PersonalAgentDatabase
    private lateinit var repository: EntryRepositoryImpl
    private lateinit var audit: AuditLogRepositoryImpl

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PersonalAgentDatabase::class.java
        ).allowMainThreadQueries().build()
        val clock = FixedClockProvider(
            LocalDateTime.of(2026, 11, 21, 10, 30),
            ZoneId.of("Asia/Shanghai")
        )
        audit = AuditLogRepositoryImpl(database.auditLogDao())
        repository = EntryRepositoryImpl(database.entryDao(), clock, audit)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun entry(id: String = "e1", title: String = "会议") = Entry(
        id = id,
        category = EntryCategory.SCHEDULE,
        title = title,
        date = EntryDate.of(2026, 11, 21),
        startTime = MinuteOfDay.of(10, 0),
        endTime = MinuteOfDay.of(11, 0),
        createdAt = AbsoluteInstant(1),
        updatedAt = AbsoluteInstant(2)
    )

    @Test
    fun createWritesCreateAudit() = runBlocking {
        repository.create(entry())

        assertEquals(1, repository.observeAll().first().size)
        assertEquals(AuditAction.CREATE, audit.observeAll().first().first().action)
    }

    @Test
    fun updateWritesDiffAudit() = runBlocking {
        repository.create(entry())
        repository.update(entry(title = "周会"))

        val latest = audit.observeAll().first().first()
        assertEquals(AuditAction.UPDATE, latest.action)
        assertTrue(latest.diff?.contains("标题: 会议 -> 周会") == true)
    }

    @Test
    fun completeArchivesAndRestoreBringsBack() = runBlocking {
        repository.create(entry())

        repository.setStatus("e1", EntryStatus.COMPLETED)
        assertEquals(1, repository.observeArchived().first().size)
        assertEquals(AuditAction.COMPLETE, audit.observeAll().first().first().action)

        var rejected = false
        try {
            repository.update(entry(title = "不应成功"))
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)

        repository.setStatus("e1", EntryStatus.ACTIVE)
        assertEquals(0, repository.observeArchived().first().size)
        assertEquals(AuditAction.RESTORE, audit.observeAll().first().first().action)
    }

    @Test
    fun cancelIsArchivedAndNotDeleted() = runBlocking {
        repository.create(entry())
        repository.setStatus("e1", EntryStatus.CANCELLED)

        assertEquals(1, repository.observeArchived().first().size)
        assertEquals(1, repository.observeAll().first().size)
        assertEquals(AuditAction.CANCEL, audit.observeAll().first().first().action)
    }

    @Test
    fun deleteRemovesEntryAndWritesAudit() = runBlocking {
        repository.create(entry())
        repository.delete("e1")

        assertEquals(0, repository.observeAll().first().size)
        assertNull(repository.getById("e1"))
        assertEquals(AuditAction.DELETE, audit.observeAll().first().first().action)
    }

    @Test
    fun archivedQueryExcludesActiveEntries() = runBlocking {
        repository.create(entry(id = "active"))
        repository.create(entry(id = "done"))
        repository.setStatus("done", EntryStatus.COMPLETED)

        val archived = repository.observeArchived().first()
        assertEquals(listOf("done"), archived.map { it.id })
        assertFalse(archived.any { it.status == EntryStatus.ACTIVE })
    }
}