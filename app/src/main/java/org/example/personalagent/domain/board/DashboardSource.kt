package org.example.personalagent.domain.board

import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.time.AbsoluteInstant
import org.example.personalagent.domain.model.time.EntryDate

interface DashboardSource {
    fun build(entries: List<Entry>, date: EntryDate, now: AbsoluteInstant): DayDashboard
}

data class DayDashboard(
    val date: EntryDate,
    val isToday: Boolean,
    val hero: HeroCard?,
    val allDayEntries: List<Entry>,
    val sections: List<DashboardSection>
)

data class DashboardSection(
    val title: String,
    val entries: List<Entry>
)

sealed interface HeroCard {
    data class InProgress(
        val entry: Entry,
        val remainingSeconds: Long,
        val progress: Float
    ) : HeroCard

    data class Upcoming(
        val entry: Entry,
        val remainingSeconds: Long
    ) : HeroCard
}