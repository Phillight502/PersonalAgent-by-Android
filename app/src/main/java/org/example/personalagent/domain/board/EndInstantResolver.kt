package org.example.personalagent.domain.board

import org.example.personalagent.domain.model.Entry
import java.time.Instant
import java.time.ZoneId

object EndInstantResolver {
    fun resolve(entry: Entry, sameDayTimed: List<Entry>, zone: ZoneId): Instant {
        entry.endInstant(zone)?.let { return it }

        val start = entry.startInstant(zone) ?: return fallbackEnd(entry, zone)
        val successors = sameDayTimed
            .filter { it.id != entry.id }
            .mapNotNull { candidate ->
                val candidateStart = candidate.startInstant(zone) ?: return@mapNotNull null
                if (candidateStart.isAfter(start)) candidate to candidateStart else null
            }
            .sortedBy { it.second }

        for ((candidate, _) in successors) {
            candidate.endInstant(zone)?.let { return it }
        }
        return fallbackEnd(entry, zone)
    }

    private fun fallbackEnd(entry: Entry, zone: ZoneId): Instant {
        val date = entry.date ?: return entry.updatedAt.toInstant()
        return date.plusDays(1).localDate.atStartOfDay(zone).toInstant()
    }
}