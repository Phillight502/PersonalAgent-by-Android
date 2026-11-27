package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryLocatorTest {
    @Test
    fun exactTitleWins() {
        val entries = listOf(
            entry("1", "周会", 10),
            entry("2", "周会准备材料", 11)
        )
        val matches = EntryLocator.match(entries, "周会")
        assertEquals(1, matches.size)
        assertEquals("1", matches.first().id)
    }

    @Test
    fun containsMatchFindsTarget() {
        val entries = listOf(
            entry("1", "下午的评审会", 15),
            entry("2", "上午的周会", 10)
        )
        val matches = EntryLocator.match(entries, "评审会")
        assertEquals(1, matches.size)
        assertEquals("1", matches.first().id)
    }

    @Test
    fun ignoresLeadingCommandWords() {
        val entries = listOf(entry("1", "临时会议", 9))
        val matches = EntryLocator.match(entries, "把临时会议")
        assertEquals(1, matches.size)
    }

    @Test
    fun multipleMatchesSortByTime() {
        val entries = listOf(
            entry("late", "评审会", 15),
            entry("early", "评审会", 10)
        )
        val matches = EntryLocator.match(entries, "评审会")
        assertEquals(listOf("early", "late"), matches.map { it.id })
    }

    @Test
    fun archivedEntriesAreNeverCandidates() {
        val entries = listOf(
            entry("done", "评审会", 10, EntryStatus.COMPLETED),
            entry("active", "评审会", 15)
        )
        val matches = EntryLocator.match(entries, "评审会")
        assertEquals(listOf("active"), matches.map { it.id })
    }

    @Test
    fun unknownTitleReturnsEmpty() {
        val entries = listOf(entry("1", "周会", 10))
        assertTrue(EntryLocator.match(entries, "完全不存在").isEmpty())
    }

    private fun entry(
        id: String,
        title: String,
        hour: Int,
        status: EntryStatus = EntryStatus.ACTIVE
    ): Entry = Entry(
        id = id,
        category = EntryCategory.SCHEDULE,
        title = title,
        date = EntryDate.of(2026, 11, 21),
        startTime = MinuteOfDay.of(hour, 0),
        status = status,
        createdAt = AbsoluteInstant(1),
        updatedAt = AbsoluteInstant(2),
        completedAt = if (status == EntryStatus.COMPLETED) AbsoluteInstant(3) else null
    )
}