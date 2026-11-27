package org.example.personalagent.domain

import org.example.personalagent.domain.board.CountdownFormatter
import org.example.personalagent.domain.board.DayDashboardSource
import org.example.personalagent.domain.board.EndInstantResolver
import org.example.personalagent.domain.board.HeroCard
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryCategory
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.domain.model.time.MinuteOfDay
import org.example.personalagent.platform.clock.FixedClockProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DomainBoardTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 11, 21)
    private val clock = FixedClockProvider(LocalDateTime.of(2026, 11, 21, 10, 30), zone)
    private val source = DayDashboardSource(clock)

    private fun entry(
        id: String,
        start: Int? = null,
        end: Int? = null,
        allDay: Boolean = false,
        date: LocalDate = today,
        status: EntryStatus = EntryStatus.ACTIVE
    ) = Entry(
        id = id,
        category = EntryCategory.SCHEDULE,
        title = id,
        date = EntryDate.of(date),
        startTime = start?.let { MinuteOfDay(it) },
        endTime = end?.let { MinuteOfDay(it) },
        allDay = allDay,
        status = status,
        createdAt = AbsoluteInstant(0),
        updatedAt = AbsoluteInstant(0)
    )

    private fun now(hour: Int = 10, minute: Int = 30): AbsoluteInstant =
        AbsoluteInstant.of(LocalDateTime.of(2026, 11, 21, hour, minute), zone)

    @Test
    fun inProgressPicksEarliestEnd() {
        val entries = listOf(
            entry("a", start = 600, end = 660),
            entry("b", start = 540, end = 720)
        )
        val hero = source.build(entries, EntryDate.of(today), now()).hero
        assertTrue(hero is HeroCard.InProgress)
        hero as HeroCard.InProgress
        assertEquals("a", hero.entry.id)
        assertEquals(1800L, hero.remainingSeconds)
        assertEquals(0.5f, hero.progress, 0.01f)
    }

    @Test
    fun upcomingWhenNothingInProgress() {
        val entries = listOf(entry("a", start = 840, end = 900))
        val hero = source.build(entries, EntryDate.of(today), now()).hero
        assertTrue(hero is HeroCard.Upcoming)
        hero as HeroCard.Upcoming
        assertEquals("a", hero.entry.id)
        assertEquals(12_600L, hero.remainingSeconds)
    }

    @Test
    fun missingEndUsesNextEntryEnd() {
        val entries = listOf(
            entry("a", start = 600),
            entry("b", start = 840, end = 900)
        )
        val hero = source.build(entries, EntryDate.of(today), now()).hero
        assertTrue(hero is HeroCard.InProgress)
        hero as HeroCard.InProgress
        assertEquals("a", hero.entry.id)
        assertEquals(16_200L, hero.remainingSeconds)
        assertEquals(0.1f, hero.progress, 0.01f)
    }

    @Test
    fun missingEndWithoutSuccessorUsesMidnight() {
        val entries = listOf(entry("a", start = 1380))
        val hero = source.build(entries, EntryDate.of(today), now(hour = 23, minute = 30)).hero
        assertTrue(hero is HeroCard.InProgress)
        hero as HeroCard.InProgress
        assertEquals(1800L, hero.remainingSeconds)
        assertEquals(0.5f, hero.progress, 0.01f)
    }

    @Test
    fun allDayIsSeparatedAndNeverHero() {
        val entries = listOf(entry("all", allDay = true, start = 600))
        val dashboard = source.build(entries, EntryDate.of(today), now())
        assertNull(dashboard.hero)
        assertEquals(listOf("all"), dashboard.allDayEntries.map { it.id })
        assertTrue(dashboard.sections.all { it.entries.isEmpty() })
    }

    @Test
    fun todayUsesSingleSectionInTimeOrder() {
        val entries = listOf(
            entry("late", start = 840, end = 900),
            entry("early", start = 540, end = 600),
            entry("current", start = 600, end = 660)
        )
        val dashboard = source.build(entries, EntryDate.of(today), now())
        assertTrue(dashboard.isToday)
        assertEquals(1, dashboard.sections.size)
        assertEquals("当日日程", dashboard.sections.first().title)
        assertEquals(listOf("early", "late"), dashboard.sections.first().entries.map { it.id })
    }

    @Test
    fun otherDayIsSplitIntoPeriodsWithoutHero() {
        val tomorrow = today.plusDays(1)
        val entries = listOf(
            entry("morning", start = 540, end = 600, date = tomorrow),
            entry("afternoon", start = 840, end = 900, date = tomorrow),
            entry("evening", start = 1140, end = 1200, date = tomorrow)
        )
        val dashboard = source.build(entries, EntryDate.of(tomorrow), now())
        assertFalse(dashboard.isToday)
        assertNull(dashboard.hero)
        assertEquals(listOf("上午", "下午", "晚上"), dashboard.sections.map { it.title })
        assertEquals(listOf("morning"), dashboard.sections[0].entries.map { it.id })
    }

    @Test
    fun countdownFormatterBoundaries() {
        assertEquals("0秒", CountdownFormatter.format(0))
        assertEquals("59秒", CountdownFormatter.format(59))
        assertEquals("1分钟0秒", CountdownFormatter.format(60))
        assertEquals("59分钟59秒", CountdownFormatter.format(3599))
        assertEquals("1小时0分钟0秒", CountdownFormatter.format(3600))
        assertEquals("1小时1分钟1秒", CountdownFormatter.format(3661))
        assertEquals("25小时0分钟0秒", CountdownFormatter.format(90_000))
    }

    @Test
    fun endResolverFallsBackThroughSuccessors() {
        val a = entry("a", start = 600)
        val b = entry("b", start = 840)
        val c = entry("c", start = 960, end = 1020)
        val resolved = EndInstantResolver.resolve(a, listOf(a, b, c), zone)
        assertEquals(LocalDateTime.of(2026, 11, 21, 17, 0), resolved.atZone(zone).toLocalDateTime())
    }

    @Test
    fun endResolverUsesMidnightWhenNoSuccessor() {
        val a = entry("a", start = 1380)
        val resolved = EndInstantResolver.resolve(a, listOf(a), zone)
        assertEquals(LocalDateTime.of(2026, 11, 22, 0, 0), resolved.atZone(zone).toLocalDateTime())
    }

    @Test
    fun endResolverHandlesCrossDayEnd() {
        val a = entry("a", start = 1380, end = 60)
        val resolved = EndInstantResolver.resolve(a, listOf(a), zone)
        assertEquals(LocalDateTime.of(2026, 11, 22, 1, 0), resolved.atZone(zone).toLocalDateTime())
    }
}