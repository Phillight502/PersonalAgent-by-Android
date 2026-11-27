package org.example.personalagent.domain.board

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.EntryStatus
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.platform.clock.ClockProvider
import java.time.ZoneId

class DayDashboardSource(
    private val clock: ClockProvider
) : DashboardSource {
    override fun build(
        entries: List<Entry>,
        date: EntryDate,
        now: AbsoluteInstant
    ): DayDashboard {
        val zone = clock.zone()
        val active = entries.filter { it.date == date && it.status == EntryStatus.ACTIVE }
        val allDay = active
            .filter { it.allDay || it.startTime == null }
            .sortedWith(compareByDescending<Entry> { it.allDay }.thenBy { it.title })
        val timed = active
            .filter { !it.allDay && it.startTime != null }
            .sortedBy { it.startTime?.value ?: Int.MAX_VALUE }
        val isToday = date.localDate == clock.today()
        val hero = if (isToday) selectHero(timed, now, zone) else null
        val sections = if (isToday) {
            val heroId = hero?.entryId()
            val rest = if (heroId == null) timed else timed.filter { it.id != heroId }
            if (rest.isEmpty()) {
                emptyList()
            } else {
                listOf(DashboardSection(TODAY_SECTION_TITLE, rest))
            }
        } else {
            buildPeriodSections(timed)
        }
        return DayDashboard(
            date = date,
            isToday = isToday,
            hero = hero,
            allDayEntries = allDay,
            sections = sections
        )
    }

    private fun selectHero(
        timed: List<Entry>,
        now: AbsoluteInstant,
        zone: ZoneId
    ): HeroCard? {
        val nowMillis = now.epochMillis
        val inProgress = timed
            .mapNotNull { entry ->
                val start = entry.startInstant(zone)?.toEpochMilli() ?: return@mapNotNull null
                val end = EndInstantResolver.resolve(entry, timed, zone).toEpochMilli()
                if (nowMillis in start until end) {
                    Triple(entry, start, end)
                } else {
                    null
                }
            }
            .minByOrNull { it.third }
        if (inProgress != null) {
            val (entry, start, end) = inProgress
            val total = (end - start).coerceAtLeast(1L)
            val elapsed = (nowMillis - start).coerceIn(0L, total)
            val remaining = ceilSeconds(end - nowMillis)
            val progress = (elapsed.toDouble() / total).toFloat().coerceIn(0f, 1f)
            return HeroCard.InProgress(entry, remaining, progress)
        }

        val next = timed
            .mapNotNull { entry ->
                val start = entry.startInstant(zone)?.toEpochMilli() ?: return@mapNotNull null
                if (start > nowMillis) entry to start else null
            }
            .minByOrNull { it.second }
            ?: return null
        return HeroCard.Upcoming(next.first, ceilSeconds(next.second - nowMillis))
    }

    private fun buildPeriodSections(timed: List<Entry>): List<DashboardSection> {
        val morning = timed.filter {
            val minutes = it.startTime?.value ?: return@filter false
            minutes < NOON_MINUTES
        }
        val afternoon = timed.filter {
            val minutes = it.startTime?.value ?: return@filter false
            minutes >= NOON_MINUTES && minutes < EVENING_MINUTES
        }
        val evening = timed.filter {
            val minutes = it.startTime?.value ?: return@filter false
            minutes >= EVENING_MINUTES
        }
        return listOfNotNull(
            if (morning.isEmpty()) null else DashboardSection("上午", morning),
            if (afternoon.isEmpty()) null else DashboardSection("下午", afternoon),
            if (evening.isEmpty()) null else DashboardSection("晚上", evening)
        )
    }

    private fun HeroCard.entryId(): String = when (this) {
        is HeroCard.InProgress -> entry.id
        is HeroCard.Upcoming -> entry.id
    }

    private fun ceilSeconds(millis: Long): Long =
        (millis.coerceAtLeast(0L) + 999) / 1000

    private companion object {
        const val NOON_MINUTES = 12 * 60
        const val EVENING_MINUTES = 18 * 60
        const val TODAY_SECTION_TITLE = "当日日程"
    }
}