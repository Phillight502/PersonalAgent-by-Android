package org.example.personalagent.domain

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.Memory
import org.example.personalagent.domain.model.MemoryCategory
import org.example.personalagent.domain.model.Message
import org.example.personalagent.domain.model.MessageRole
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.model.Ulid
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DomainEntityTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun instant(value: Long = 0L) = AbsoluteInstant(value)

    private fun entry(
        category: EntryCategory = EntryCategory.SCHEDULE,
        title: String = "会议",
        date: EntryDate? = EntryDate.of(2026, 11, 21),
        start: MinuteOfDay? = MinuteOfDay.of(23, 0),
        end: MinuteOfDay? = MinuteOfDay.of(1, 0),
        allDay: Boolean = false,
        reminderEnabled: Boolean = true,
        status: EntryStatus = EntryStatus.ACTIVE,
        completedAt: AbsoluteInstant? = null
    ) = Entry(
        id = "e1",
        category = category,
        title = title,
        date = date,
        startTime = start,
        endTime = end,
        allDay = allDay,
        reminderEnabled = reminderEnabled,
        status = status,
        createdAt = instant(1),
        updatedAt = instant(2),
        completedAt = completedAt
    )

    @Test
    fun entryRejectsBlankTitle() {
        assertThrows(IllegalArgumentException::class.java) { entry(title = "   ") }
    }

    @Test
    fun entryRequiresCompletionTimeWhenCompleted() {
        assertThrows(IllegalArgumentException::class.java) {
            entry(status = EntryStatus.COMPLETED)
        }
        val completed = entry(status = EntryStatus.COMPLETED, completedAt = instant(3))
        assertEquals(EntryStatus.COMPLETED, completed.status)
    }

    @Test
    fun entryRejectsCompletionTimeForActive() {
        assertThrows(IllegalArgumentException::class.java) {
            entry(status = EntryStatus.ACTIVE, completedAt = instant(3))
        }
        assertThrows(IllegalArgumentException::class.java) {
            entry(status = EntryStatus.CANCELLED, completedAt = instant(3))
        }
    }

    @Test
    fun endTimeBeforeStartMeansNextDay() {
        val result = entry().endInstant(zone)
        assertNotNull(result)
        assertEquals(
            LocalDateTime.of(2026, 11, 22, 1, 0),
            result!!.atZone(zone).toLocalDateTime()
        )
    }

    @Test
    fun remindableRequiresActiveReminderAndTime() {
        assertTrue(entry().isRemindable)
        assertFalse(entry(reminderEnabled = false).isRemindable)
        assertFalse(entry(allDay = true).isRemindable)
        assertFalse(entry(date = null, start = null, end = null).isRemindable)
        assertFalse(entry(status = EntryStatus.CANCELLED).isRemindable)
    }

    @Test
    fun onlyScheduleWithFixedTimeOccupiesSlot() {
        assertTrue(entry().occupiesTimeSlot)
        assertFalse(entry(allDay = true).occupiesTimeSlot)
        assertFalse(entry(category = EntryCategory.TODO).occupiesTimeSlot)
        assertFalse(
            entry(
                category = EntryCategory.SCHEDULE,
                date = null,
                start = null,
                end = null
            ).occupiesTimeSlot
        )
    }

    @Test
    fun archivedEntryIsReadOnly() {
        assertThrows(IllegalArgumentException::class.java) {
            entry(status = EntryStatus.CANCELLED).requireActive()
        }
        entry().requireActive()
    }

    @Test
    fun memoryRequiresContentAndValidAnniversary() {
        val memory = Memory(
            id = "m1",
            category = MemoryCategory.PROFILE,
            content = "不吃辣",
            createdAt = instant(1),
            updatedAt = instant(2)
        )
        assertEquals("不吃辣", memory.content)
        assertThrows(IllegalArgumentException::class.java) {
            Memory(
                id = "m2",
                category = MemoryCategory.PROFILE,
                content = " ",
                createdAt = instant(1),
                updatedAt = instant(2)
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            Memory(
                id = "m3",
                category = MemoryCategory.ANNIVERSARY,
                content = "生日",
                anniversaryMonthDay = 230,
                createdAt = instant(1),
                updatedAt = instant(2)
            )
        }
        val anniversary = Memory(
            id = "m4",
            category = MemoryCategory.ANNIVERSARY,
            content = "妈妈生日",
            anniversaryMonthDay = 601,
            createdAt = instant(1),
            updatedAt = instant(2)
        )
        assertEquals(601, anniversary.anniversaryMonthDay)
    }

    @Test
    fun messageAllowsImageOnlyForUser() {
        val userImage = Message(
            id = Ulid.newId(),
            role = MessageRole.USER,
            imageUri = "content://image",
            createdAt = instant()
        )
        assertNull(userImage.text)
        assertThrows(IllegalArgumentException::class.java) {
            Message(
                id = Ulid.newId(),
                role = MessageRole.ASSISTANT,
                imageUri = "content://image",
                createdAt = instant()
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            Message(
                id = Ulid.newId(),
                role = MessageRole.USER,
                text = " ",
                createdAt = instant()
            )
        }
    }

    @Test
    fun settingsDefaultsMatchSpecification() {
        val settings = Settings.defaults()
        assertTrue(settings.remindersEnabled)
        assertTrue(settings.statusBarEnabled)
        assertTrue(settings.confirmCreate)
        assertTrue(settings.confirmModifyCancel)
        assertEquals(30, settings.bufferMinutes)
        assertEquals("", settings.textModel)
        assertEquals("", settings.imageModel)
        assertFalse(settings.ttsEnabled)
        assertFalse(settings.deepThinkingEnabled)
        assertFalse(settings.agreementAccepted)
        assertFalse(settings.notificationPermissionRequested)
        assertNull(settings.lastReadMessageId)
    }

    @Test
    fun settingsRejectsInvalidBuffer() {
        assertThrows(IllegalArgumentException::class.java) {
            Settings(bufferMinutes = 10)
        }
    }

    @Test
    fun ulidIsTimeOrderedAndFixedLength() {
        val early = Ulid.newId(1_700_000_000_000)
        val late = Ulid.newId(1_700_000_000_001)
        assertEquals(26, early.length)
        assertTrue(early < late)
        assertNotEquals(Ulid.newId(1_700_000_000_000), Ulid.newId(1_700_000_000_000))
    }
}