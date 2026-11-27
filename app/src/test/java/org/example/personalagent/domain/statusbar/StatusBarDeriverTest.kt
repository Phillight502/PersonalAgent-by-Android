package org.example.personalagent.domain.statusbar

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class StatusBarDeriverTest {
    private val today = LocalDate.of(2026, 11, 21)
    private val now = today.atTime(14, 30)

    private fun entry(
        title: String = "产品评审",
        date: LocalDate? = today,
        start: Int? = 14 * 60,
        end: Int? = 15 * 60,
        category: EntryCategory = EntryCategory.SCHEDULE,
        allDay: Boolean = false,
        location: String? = null,
        status: EntryStatus = EntryStatus.ACTIVE
    ) = Entry(
        id = title,
        category = category,
        title = title,
        date = date?.let { EntryDate.of(it) },
        startTime = start?.let { MinuteOfDay(it) },
        endTime = end?.let { MinuteOfDay(it) },
        allDay = allDay,
        location = location,
        status = status,
        createdAt = AbsoluteInstant(0),
        updatedAt = AbsoluteInstant(0),
        completedAt = if (status == EntryStatus.COMPLETED) AbsoluteInstant(0) else null
    )

    @Test
    fun inProgressShowsRemainingMinutes() {
        val content = StatusBarDeriver.derive(
            listOf(entry(location = "会议室")),
            now
        )
        assertEquals(StatusBarState.IN_PROGRESS, content.state)
        assertEquals("产品评审", content.title)
        assertEquals("进行中 · 14:00–15:00 · 会议室 · 剩余 30 分钟", content.collapsed)
        assertNull(content.expanded)
        assertEquals(now.toLocalDate().atTime(15, 0), content.nextTransition)
    }

    @Test
    fun inProgressCountsExtraItems() {
        val content = StatusBarDeriver.derive(
            listOf(
                entry(title = "A", start = 14 * 60, end = 15 * 60),
                entry(title = "B", start = 14 * 60 + 10, end = 15 * 60 + 30)
            ),
            now
        )
        assertEquals(StatusBarState.IN_PROGRESS, content.state)
        assertEquals("A", content.title)
        assertEquals("另有 1 项进行中", content.expanded)
    }

    @Test
    fun inProgressShowsEndingSoonUnderOneMinute() {
        val content = StatusBarDeriver.derive(
            listOf(entry(start = 14 * 60, end = 14 * 60 + 1)),
            today.atTime(14, 0, 59)
        )
        assertEquals(StatusBarState.IN_PROGRESS, content.state)
        assertEquals("进行中 · 14:00–14:01 · 即将结束", content.collapsed)
    }

    @Test
    fun nextScheduleShowsCountdownAndLocation() {
        val content = StatusBarDeriver.derive(
            listOf(entry(title = "周会", start = 16 * 60, end = 17 * 60, location = "会议室")),
            now
        )
        assertEquals(StatusBarState.NEXT, content.state)
        assertEquals("周会", content.title)
        assertEquals("下一项 · 16:00 · 会议室 · 还有 1 小时 30 分钟", content.collapsed)
    }

    @Test
    fun nextTodoShowsDeadlineAndCoundown() {
        val content = StatusBarDeriver.derive(
            listOf(
                entry(
                    title = "交材料",
                    category = EntryCategory.TODO,
                    start = 18 * 60,
                    end = null
                )
            ),
            now
        )
        assertEquals(StatusBarState.NEXT, content.state)
        assertEquals("下一项 · 今天 18:00 截止 · 还有 3 小时 30 分钟", content.collapsed)
    }

    @Test
    fun nextTodoWithoutTimeShowsToday() {
        val content = StatusBarDeriver.derive(
            listOf(
                entry(
                    title = "整理照片",
                    category = EntryCategory.TODO,
                    start = null,
                    end = null
                )
            ),
            now
        )
        assertEquals(StatusBarState.NEXT, content.state)
        assertEquals("下一项 · 今天内", content.collapsed)
        assertNull(content.expanded)
    }

    @Test
    fun otherDueTodosAreCounted() {
        val content = StatusBarDeriver.derive(
            listOf(
                entry(title = "交材料", category = EntryCategory.TODO, start = 18 * 60, end = null),
                entry(title = "买药", category = EntryCategory.TODO, start = 19 * 60, end = null)
            ),
            now
        )
        assertEquals("下一项 · 今天 18:00 截止 · 还有 3 小时 30 分钟", content.collapsed)
        assertEquals("另有 1 项待办今日截止", content.expanded)
    }

    @Test
    fun dayEndedShowsTomorrowFirst() {
        val past = entry(title = "晨会", start = 9 * 60, end = 10 * 60)
        val tomorrowFirst = entry(
            title = "站会",
            date = today.plusDays(1),
            start = 9 * 60,
            end = 10 * 60
        )
        val content = StatusBarDeriver.derive(listOf(past, tomorrowFirst), now)
        assertEquals(StatusBarState.DAY_ENDED, content.state)
        assertEquals("今天的安排都结束了", content.title)
        assertEquals("今天的安排都结束了 · 明天 09:00 站会", content.collapsed)
    }

    @Test
    fun dayEndedAfterTodayWhenTomorrowEmpty() {
        val past = entry(title = "晨会", start = 9 * 60, end = 10 * 60)
        val later = entry(
            title = "牙科",
            date = today.plusDays(3),
            start = 10 * 60,
            end = 11 * 60
        )
        val content = StatusBarDeriver.derive(listOf(past, later), now)
        assertEquals(StatusBarState.DAY_ENDED, content.state)
        assertEquals("今天的安排都结束了 · 11-24 10:00 牙科", content.collapsed)
    }

    @Test
    fun quietDaysShowsNearestFutureAndUndated() {
        val medical = entry(
            title = "牙科",
            date = today.plusDays(3),
            start = 10 * 60,
            end = 11 * 60
        )
        val undatedA = entry(
            title = "整理照片",
            date = null,
            start = null,
            end = null,
            category = EntryCategory.PLAN
        )
        val undatedB = entry(
            title = "学吉他",
            date = null,
            start = null,
            end = null,
            category = EntryCategory.PLAN
        )
        val content = StatusBarDeriver.derive(listOf(medical, undatedA, undatedB), now)
        assertEquals(StatusBarState.QUIET_DAYS, content.state)
        assertEquals("近两天没有固定安排", content.title)
        assertEquals("近两天没有固定安排 · 11-24 10:00 牙科", content.collapsed)
        assertEquals("无期限：学吉他、整理照片", content.expanded)
    }

    @Test
    fun noPlansWhenNothingExists() {
        val content = StatusBarDeriver.derive(emptyList(), now)
        assertEquals(StatusBarState.NO_PLANS, content.state)
        assertEquals("今日无安排", content.title)
        assertEquals("今天没有固定日程，点击安排", content.collapsed)
    }

    @Test
    fun inProgressHasPriorityOverNext() {
        val running = entry(title = "评审", start = 14 * 60, end = 15 * 60)
        val next = entry(title = "周会", start = 16 * 60, end = 17 * 60)
        val content = StatusBarDeriver.derive(listOf(running, next), now)
        assertEquals(StatusBarState.IN_PROGRESS, content.state)
        assertEquals("评审", content.title)
    }

    @Test
    fun allDaySortsAfterTimedItems() {
        val allDay = entry(title = "团建", start = null, end = null, allDay = true)
        val timed = entry(title = "周会", start = 16 * 60, end = 17 * 60)
        val content = StatusBarDeriver.derive(listOf(allDay, timed), now)
        assertEquals(StatusBarState.NEXT, content.state)
        assertEquals("周会", content.title)
    }

    @Test
    fun allDayShowsAllDayLabel() {
        val allDay = entry(title = "团建", start = null, end = null, allDay = true)
        val content = StatusBarDeriver.derive(listOf(allDay), now)
        assertEquals(StatusBarState.NEXT, content.state)
        assertEquals("下一项 · 全天", content.collapsed)
    }

    @Test
    fun completedEntriesAreIgnored() {
        val done = entry(
            title = "晨会",
            start = 9 * 60,
            end = 10 * 60,
            status = EntryStatus.COMPLETED
        )
        val content = StatusBarDeriver.derive(listOf(done), now)
        assertEquals(StatusBarState.NO_PLANS, content.state)
    }

    @Test
    fun nextRefreshUsesTransitionOrFallback() {
        val content = StatusBarDeriver.derive(
            listOf(entry(start = 14 * 60, end = 15 * 60)),
            now
        )
        assertEquals(today.atTime(15, 0), StatusBarDeriver.nextRefreshAt(content, now))

        val fallbackContent = StatusBarContent(
            state = StatusBarState.NO_PLANS,
            title = "今日无安排",
            collapsed = "今天没有固定日程，点击安排"
        )
        val fallback = StatusBarDeriver.nextRefreshAt(fallbackContent, LocalDateTime.of(2026, 11, 21, 23, 50))
        assertTrue(fallback.isAfter(LocalDateTime.of(2026, 11, 21, 23, 50)))
    }
}