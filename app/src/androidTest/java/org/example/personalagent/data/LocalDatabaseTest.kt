package org.example.personalagent.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.example.personalagent.data.local.PersonalAgentDatabase
import org.example.personalagent.data.local.mapper.toEntity
import org.example.personalagent.domain.model.AuditAction
import org.example.personalagent.domain.model.AuditActor
import org.example.personalagent.domain.model.AuditLog
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.Memory
import org.example.personalagent.domain.model.MemoryCategory
import org.example.personalagent.domain.model.Message
import org.example.personalagent.domain.model.MessageRole
import org.example.personalagent.domain.model.RejectedFingerprint
import org.example.personalagent.domain.model.Ulid
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalDatabaseTest {
    private lateinit var database: PersonalAgentDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            PersonalAgentDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun instant(value: Long) = AbsoluteInstant(value)

    private fun entry(
        id: String = "e1",
        date: EntryDate? = EntryDate.of(2026, 11, 21)
    ) = Entry(
        id = id,
        category = EntryCategory.SCHEDULE,
        title = "会议",
        date = date,
        startTime = MinuteOfDay.of(10, 0),
        endTime = MinuteOfDay.of(11, 0),
        createdAt = instant(1),
        updatedAt = instant(2)
    )

    @Test
    fun entryCrudAndFiltering() = runBlocking {
        val dao = database.entryDao()
        dao.insert(entry().toEntity())
        assertEquals("会议", dao.getById("e1")?.title)
        assertEquals(1, dao.observeAll().first().size)

        dao.update(entry().copy(title = "改期会议", updatedAt = instant(3)).toEntity())
        assertEquals("改期会议", dao.getById("e1")?.title)

        dao.insert(entry(id = "e2", date = EntryDate.of(2026, 11, 25)).toEntity())
        val between = dao.observeBetween(
            EntryDate.of(2026, 11, 20).epochDay,
            EntryDate.of(2026, 11, 22).epochDay
        ).first()
        assertEquals(listOf("e1"), between.map { it.id })

        val active = dao.observeFiltered(
            EntryStatus.ACTIVE.name,
            EntryCategory.SCHEDULE.name
        ).first()
        assertEquals(2, active.size)

        dao.delete("e1")
        assertNull(dao.getById("e1"))
    }

    @Test
    fun entryStatusUpdateClearsCompletionOnRestore() = runBlocking {
        val dao = database.entryDao()
        dao.insert(entry().toEntity())

        dao.updateStatus("e1", EntryStatus.COMPLETED.name, 100L, 101L)
        val completed = dao.getById("e1")
        assertNotNull(completed)
        assertEquals(EntryStatus.COMPLETED.name, completed!!.status)
        assertEquals(100L, completed.completedAtEpochMillis)

        dao.updateStatus("e1", EntryStatus.ACTIVE.name, null, 102L)
        assertNull(dao.getById("e1")!!.completedAtEpochMillis)
    }

    @Test
    fun messageOrderingAndLatestAssistant() = runBlocking {
        val dao = database.messageDao()
        val first = Message(
            id = Ulid.newId(1_000),
            role = MessageRole.USER,
            text = "你好",
            createdAt = instant(1_000)
        )
        val second = Message(
            id = Ulid.newId(2_000),
            role = MessageRole.ASSISTANT,
            text = "在",
            createdAt = instant(2_000)
        )
        val third = Message(
            id = Ulid.newId(3_000),
            role = MessageRole.ASSISTANT,
            text = "请说",
            createdAt = instant(3_000)
        )
        dao.insert(first.toEntity())
        dao.insert(second.toEntity())
        dao.insert(third.toEntity())

        val recent = dao.observeRecentDesc(2).first()
        assertEquals(listOf(third.id, second.id), recent.map { it.id })
        assertEquals(third.id, dao.latestIdByRole(MessageRole.ASSISTANT.name))

        dao.delete(second.id)
        assertNull(dao.getById(second.id))
    }

    @Test
    fun memorySearchByKeywordAndCategory() = runBlocking {
        val dao = database.memoryDao()
        dao.insert(
            Memory(
                id = "m1",
                category = MemoryCategory.PROFILE,
                content = "不吃辣",
                createdAt = instant(1),
                updatedAt = instant(1)
            ).toEntity()
        )
        dao.insert(
            Memory(
                id = "m2",
                category = MemoryCategory.CONTACT,
                title = "小王",
                content = "电话 123",
                createdAt = instant(2),
                updatedAt = instant(2)
            ).toEntity()
        )

        assertEquals(1, dao.search("辣", null).size)
        assertEquals(1, dao.search("小王", MemoryCategory.CONTACT.name).size)
        assertEquals(0, dao.search("小王", MemoryCategory.PROFILE.name).size)

        dao.delete("m1")
        assertEquals(1, dao.observeAll().first().size)
    }

    @Test
    fun auditLogIsAppendOnlyAndAutoIncremented() = runBlocking {
        val dao = database.auditLogDao()
        val firstId = dao.insert(
            AuditLog(
                actor = AuditActor.USER,
                action = AuditAction.CREATE,
                objectId = "e1",
                createdAt = instant(1)
            ).toEntity()
        )
        val secondId = dao.insert(
            AuditLog(
                actor = AuditActor.ASSISTANT,
                action = AuditAction.UPDATE,
                objectId = "e1",
                diff = "title: A -> B",
                createdAt = instant(2)
            ).toEntity()
        )

        assertTrue(firstId > 0)
        assertTrue(secondId > firstId)
        val logs = dao.observeAll().first()
        assertEquals(2, logs.size)
        assertEquals(secondId, logs.first().id)
    }

    @Test
    fun rejectedFingerprintLifecycle() = runBlocking {
        val dao = database.rejectedFingerprintDao()
        assertFalse(dao.exists("fp-1"))

        dao.insert(RejectedFingerprint("fp-1", instant(1)).toEntity())
        assertTrue(dao.exists("fp-1"))
        assertEquals(1, dao.observeAll().first().size)

        dao.delete("fp-1")
        assertFalse(dao.exists("fp-1"))

        dao.insert(RejectedFingerprint("fp-2", instant(2)).toEntity())
        dao.clear()
        assertFalse(dao.exists("fp-2"))
    }
}