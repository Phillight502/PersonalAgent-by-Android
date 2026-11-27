package org.example.personalagent.domain.chat

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.platform.clock.FixedClockProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class QueryServiceTest {
    private lateinit var clock: FixedClockProvider
    private lateinit var service: QueryService

    @Before
    fun setUp() {
        clock = FixedClockProvider(
            LocalDateTime.of(2026, 11, 21, 10, 0),
            ZoneId.of("Asia/Shanghai")
        )
        service = QueryService(clock)
    }

    @Test
    fun groupsTimedAllDayAndUntimedEntries() {
        val entries = listOf(
            entry("会议", EntryCategory.SCHEDULE, start = MinuteOfDay.of(9, 0), end = MinuteOfDay.of(10, 0)),
            entry("团建", EntryCategory.SCHEDULE, allDay = true),
            entry("交材料", EntryCategory.TODO, start = null)
        )
        val plan = service.collect(entries, EntryDate.of(LocalDate.of(2026, 11, 21)))
        assertEquals(1, plan.timed.size)
        assertEquals(1, plan.allDay.size)
        assertEquals(1, plan.untimed.size)
        val text = service.format(plan)
        assertTrue(text.contains("09:00"))
        assertTrue(text.contains("全天"))
        assertTrue(text.contains("团建"))
        assertTrue(text.contains("交材料"))
    }

    @Test
    fun resolvesTomorrow() {
        val resolution = service.resolve("明天", emptyList())
        assertTrue(resolution is QueryResolution.Ready)
        val plan = (resolution as QueryResolution.Ready).plan
        assertEquals(LocalDate.of(2026, 11, 22), plan.date.localDate)
        assertTrue(plan.isEmpty)
    }

    @Test
    fun overduePromptAppearsWhenNextStartsWithinThirtyMinutes() {
        val entries = listOf(
            entry("晨会", EntryCategory.SCHEDULE, start = MinuteOfDay.of(9, 0), end = MinuteOfDay.of(10, 0)),
            entry("下一项", EntryCategory.SCHEDULE, start = MinuteOfDay.of(10, 20), end = MinuteOfDay.of(11, 0))
        )
        val prompt = service.overduePrompt(entries, LocalDate.of(2026, 11, 21))
        assertNotNull(prompt)
        assertTrue(prompt!!.contains("晨会"))
        assertTrue(prompt.contains("09:00"))
    }

    @Test
    fun overduePromptAbsentWhenNextIsFarAway() {
        val entries = listOf(
            entry("晨会", EntryCategory.SCHEDULE, start = MinuteOfDay.of(9, 0), end = MinuteOfDay.of(9, 30)),
            entry("晚一点", EntryCategory.SCHEDULE, start = MinuteOfDay.of(11, 0), end = MinuteOfDay.of(12, 0))
        )
        assertNull(service.overduePrompt(entries, LocalDate.of(2026, 11, 21)))
    }

    private fun entry(
        title: String,
        category: EntryCategory,
        start: MinuteOfDay? = null,
        end: MinuteOfDay? = null,
        allDay: Boolean = false
    ): Entry = Entry(
        id = title,
        category = category,
        title = title,
        date = EntryDate.of(2026, 11, 21),
        startTime = start,
        endTime = end,
        allDay = allDay,
        status = EntryStatus.ACTIVE,
        createdAt = AbsoluteInstant(1),
        updatedAt = AbsoluteInstant(2)
    )
}