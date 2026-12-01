package com.muthukumar.northstar.domain

import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Looking back (design principle: compare only with your own recent average; streaks pause,
 * they are never "lost"; rest days count as rest).
 */
object Insights {

    data class Summary(
        /** 12 weeks × 7 days, oldest week first, Monday first. null = a future day. */
        val sky: List<List<Int?>>,
        val thisWeek: Int,
        /** Average completions per week over the 4 weeks before this one. */
        val fourWeekAverage: Double,
        /** Days in a row (ending today or yesterday) with at least one completion; rest days don't break it. */
        val streak: Int,
        /** True when today has nothing done yet but the streak is still alive from yesterday. */
        val streakWaiting: Boolean,
        val longestStreak: Int,
        /** Completions by part of day: morning (5–12), afternoon (12–17), evening (17–22), night. */
        val partsOfDay: List<Pair<String, Int>>,
        /** Completions in the last 4 weeks by area (projects roll up to their area); "No area" last. */
        val areas: List<Pair<String, Int>>,
        val total12Weeks: Int,
    )

    fun summarize(
        tasks: Collection<Task>,
        areas: List<Area>,
        projects: List<Project>,
        today: LocalDate,
        zone: ZoneId,
        restDays: Set<DayOfWeek> = emptySet(),
    ): Summary {
        val done = tasks.filter { it.status == TaskStatus.Done && it.completedAt != null }
        val byDay = done.groupingBy { it.completedAt!!.atZone(zone).toLocalDate() }.eachCount()

        val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val firstMonday = thisMonday.minusWeeks(11)
        val sky = (0 until 12).map { w ->
            (0 until 7).map { d ->
                val day = firstMonday.plusWeeks(w.toLong()).plusDays(d.toLong())
                if (day.isAfter(today)) null else byDay[day] ?: 0
            }
        }
        fun weekCount(monday: LocalDate) = (0 until 7).sumOf { byDay[monday.plusDays(it.toLong())] ?: 0 }
        val thisWeek = weekCount(thisMonday)
        val avg = (1..4).sumOf { weekCount(thisMonday.minusWeeks(it.toLong())) } / 4.0

        // Streak: walk back from today; rest days neither add nor break.
        fun active(d: LocalDate) = (byDay[d] ?: 0) > 0
        val waiting = !active(today)
        var cursor = if (waiting) today.minusDays(1) else today
        var streak = 0
        var guard = 0
        while (guard++ < 400) {
            when {
                active(cursor) -> streak++
                cursor.dayOfWeek in restDays -> Unit
                else -> break
            }
            cursor = cursor.minusDays(1)
        }
        // Longest streak in the 12-week window.
        var longest = 0
        var run = 0
        var d = firstMonday
        while (!d.isAfter(today)) {
            when {
                active(d) -> { run++; longest = maxOf(longest, run) }
                d.dayOfWeek in restDays -> Unit
                else -> run = 0
            }
            d = d.plusDays(1)
        }

        val recent = done.filter { ChronoUnit.DAYS.between(it.completedAt!!.atZone(zone).toLocalDate(), today) < 28 }
        val parts = listOf("Morning", "Afternoon", "Evening", "Night")
        val partCounts = recent.groupingBy {
            when (it.completedAt!!.atZone(zone).hour) { in 5..11 -> 0; in 12..16 -> 1; in 17..21 -> 2; else -> 3 }
        }.eachCount()

        val areaOf = { t: Task -> t.areaId ?: projects.firstOrNull { it.id == t.projectId }?.areaId }
        val areaCounts = recent.groupingBy { areaOf(it) }.eachCount()
        val areaRows = areas.map { it.name to (areaCounts[it.id] ?: 0) }.filter { it.second > 0 }.sortedByDescending { it.second } +
            listOfNotNull(areaCounts[null]?.let { "No area" to it })

        return Summary(
            sky = sky, thisWeek = thisWeek, fourWeekAverage = avg, streak = streak, streakWaiting = waiting && streak > 0,
            longestStreak = maxOf(longest, streak), partsOfDay = parts.mapIndexed { i, p -> p to (partCounts[i] ?: 0) },
            areas = areaRows, total12Weeks = sky.flatten().sumOf { it ?: 0 },
        )
    }

    /** Projects with open tasks and no activity (edits or completions) for [days] days. */
    fun staleProjects(tasks: Collection<Task>, projects: List<Project>, today: LocalDate, zone: ZoneId, days: Long = 14): List<Project> =
        projects.filter { !it.completed }.filter { p ->
            val mine = tasks.filter { it.projectId == p.id && it.status != TaskStatus.Trashed }
            if (mine.none { it.isOpen }) return@filter false
            val last = mine.maxOfOrNull { maxOf(it.updatedAt, it.completedAt ?: it.updatedAt) } ?: return@filter false
            ChronoUnit.DAYS.between(last.atZone(zone).toLocalDate(), today) >= days
        }
}
