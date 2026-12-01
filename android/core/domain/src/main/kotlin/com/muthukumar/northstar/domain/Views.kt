package com.muthukumar.northstar.domain

import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** How many days before a deadline a task shows in Today under "Coming up". */
const val DEADLINE_LEAD_DAYS = 2L

/** Trash keeps tasks this long before purging. */
const val TRASH_DAYS = 30L

/** A task is visible in date-driven views once its start date (if any) has arrived. */
fun Task.started(today: LocalDate) = start?.isAfter(today) != true

/** Open, not parked, top-level or subtask: candidates for Today/Upcoming/Anytime. */
private fun Task.active() = status == TaskStatus.Open && !someday

data class TodayView(
    val northStar: Task?,
    val fromEarlier: List<Task>,
    val today: List<Task>,
    val evening: List<Task>,
    val comingUp: List<Task>,
) {
    val all get() = listOfNotNull(northStar) + fromEarlier + today + evening + comingUp
    val isEmpty get() = all.isEmpty()
    val openCount get() = all.size
}

/** Order inside Today: manual order when set, then priority, then due time, then creation. */
private val todayOrder = compareBy<Task>({ it.todayOrder ?: Double.MAX_VALUE }, { it.priority }, { it.dueTime }, { it.order }, { it.createdAt })

fun todayView(tasks: Collection<Task>, today: LocalDate): TodayView {
    val active = tasks.filter { it.active() && it.started(today) }
    val northStar = active.firstOrNull { it.northStarOn == today }
    val rest = active.filter { it.id != northStar?.id }
    val fromEarlier = rest.filter { it.due?.isBefore(today) == true }.sortedWith(compareBy<Task>({ it.due }, { it.priority }, { it.order }))
    val dueToday = rest.filter { it.due == today || (it.due == null && it.start == today) }
    val (evening, day) = dueToday.partition { it.evening }
    val shownIds = (fromEarlier + dueToday).map { it.id }.toSet()
    val comingUp = rest.filter {
        it.id !in shownIds && it.deadline != null &&
            it.deadline?.isAfter(today.plusDays(DEADLINE_LEAD_DAYS)) == false &&
            it.due?.isAfter(today) != false
    }.sortedBy { it.deadline }
    return TodayView(northStar, fromEarlier, day.sortedWith(todayOrder), evening.sortedWith(todayOrder), comingUp)
}

fun inboxView(tasks: Collection<Task>): List<Task> =
    tasks.filter { it.isInbox }.sortedByDescending { it.createdAt }

/** Inbox gets a dot (not a count) once something has waited more than 2 days. */
fun inboxNeedsAttention(tasks: Collection<Task>, now: java.time.Instant): Boolean =
    tasks.any { it.isInbox && ChronoUnit.HOURS.between(it.createdAt, now) > 48 }

sealed interface UpcomingGroup {
    val tasks: List<Task>
    data class Day(val date: LocalDate, override val tasks: List<Task>) : UpcomingGroup
    data class Week(val start: LocalDate, override val tasks: List<Task>) : UpcomingGroup
    data class Month(val month: java.time.YearMonth, override val tasks: List<Task>) : UpcomingGroup
}

/** A dimmed preview of a future recurrence, shown in Upcoming (not a real task). */
data class Ghost(val task: Task, val date: LocalDate)

/** The date a task is listed under in Upcoming: its due date, or its start date if it has none. */
fun Task.plannedDate(): LocalDate? = due ?: start

/**
 * Upcoming: days for the next 14 days (including empty days, so the list reads as a calendar),
 * then weeks until the end of the next month, then months.
 */
fun upcomingView(tasks: Collection<Task>, today: LocalDate, weekStart: DayOfWeek = DayOfWeek.MONDAY): List<UpcomingGroup> {
    val future = tasks.filter { it.active() }.mapNotNull { t ->
        val d = t.plannedDate() ?: t.deadline?.takeIf { it.isAfter(today) }
        if (d != null && d.isAfter(today)) d to t else null
    }.sortedWith(compareBy({ it.first }, { it.second.priority }, { it.second.order }))
    val dayLimit = today.plusDays(14)
    val groups = mutableListOf<UpcomingGroup>()
    var d = today.plusDays(1)
    while (!d.isAfter(dayLimit)) {
        val day = d
        groups += UpcomingGroup.Day(day, future.filter { it.first == day }.map { it.second })
        d = d.plusDays(1)
    }
    val rest = future.filter { it.first.isAfter(dayLimit) }
    val weekLimit = today.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth())
    rest.filter { !it.first.isAfter(weekLimit) }
        .groupBy { it.first.with(TemporalAdjusters.previousOrSame(weekStart)) }
        .toSortedMap().forEach { (start, v) -> groups += UpcomingGroup.Week(start, v.map { it.second }) }
    rest.filter { it.first.isAfter(weekLimit) }
        .groupBy { java.time.YearMonth.from(it.first) }
        .toSortedMap().forEach { (m, v) -> groups += UpcomingGroup.Month(m, v.map { it.second }) }
    return groups
}

/** Next [count] occurrences after the current one, for dimmed previews in Upcoming. */
fun ghosts(task: Task, count: Int = 3): List<Ghost> {
    val rule = task.recurrence ?: return emptyList()
    var anchor = task.due ?: return emptyList()
    val out = mutableListOf<Ghost>()
    var r = rule
    repeat(count) {
        val next = Recurrences.next(r, anchor) ?: return out
        out += Ghost(task, next)
        anchor = next
        r = r.copy(occurrences = r.occurrences + 1)
    }
    return out
}

data class AnytimeGroup(val area: Area?, val project: Project?, val tasks: List<Task>)

/** Anytime: active, started, no due date, not in Inbox; grouped by area → project. */
fun anytimeView(tasks: Collection<Task>, areas: List<Area>, projects: List<Project>, today: LocalDate): List<AnytimeGroup> {
    val list = tasks.filter { it.active() && it.started(today) && it.due == null && !it.isInbox && it.parentId == null }
    val projectById = projects.associateBy { it.id }
    val areaById = areas.associateBy { it.id }
    return list.groupBy { it.projectId to (it.areaId ?: it.projectId?.let { p -> projectById[p]?.areaId }) }
        .map { (k, v) -> AnytimeGroup(k.second?.let(areaById::get), k.first?.let(projectById::get), v.sortedBy { it.order }) }
        .sortedWith(compareBy({ it.area?.order ?: -1.0 }, { it.project?.order ?: -1.0 }))
}

fun somedayView(tasks: Collection<Task>): List<Task> = tasks.filter { it.status == TaskStatus.Open && it.someday }.sortedBy { it.order }

data class LogbookDay(val date: LocalDate, val tasks: List<Task>)

fun logbookView(tasks: Collection<Task>, zone: java.time.ZoneId): List<LogbookDay> =
    tasks.filter { (it.status == TaskStatus.Done || it.status == TaskStatus.Skipped) && it.completedAt != null }
        .sortedByDescending { it.completedAt }
        .groupBy { it.completedAt!!.atZone(zone).toLocalDate() }
        .map { (d, v) -> LogbookDay(d, v) }

fun trashView(tasks: Collection<Task>): List<Task> = tasks.filter { it.status == TaskStatus.Trashed }.sortedByDescending { it.trashedAt }

/** Tasks in a project, grouped by section (null = no section). Completed tasks are excluded. */
fun projectView(tasks: Collection<Task>, project: Project): List<Pair<com.muthukumar.northstar.model.Section?, List<Task>>> {
    val open = tasks.filter { it.projectId == project.id && it.status == TaskStatus.Open && it.parentId == null }
    val bySection = open.groupBy { it.sectionId }
    val loose = bySection[null].orEmpty().sortedBy { it.order }
    return listOf(null to loose) + project.sections.sortedBy { it.order }.map { s -> s to bySection[s.id].orEmpty().sortedBy { it.order } }
}

fun projectProgress(tasks: Collection<Task>, projectId: String): Pair<Int, Int> {
    val all = tasks.filter { it.projectId == projectId && it.parentId == null && it.status != TaskStatus.Trashed }
    return all.count { it.status == TaskStatus.Done } to all.size
}

/** (done, total) for every project in one pass over the tasks. */
fun allProjectProgress(tasks: Collection<Task>): Map<String, Pair<Int, Int>> {
    val out = HashMap<String, IntArray>()
    for (t in tasks) {
        val pid = t.projectId ?: continue
        if (t.parentId != null || t.status == TaskStatus.Trashed) continue
        val a = out.getOrPut(pid) { IntArray(2) }
        if (t.status == TaskStatus.Done) a[0]++
        a[1]++
    }
    return out.mapValues { it.value[0] to it.value[1] }
}

fun subtasks(tasks: Collection<Task>, parentId: String) = tasks.filter { it.parentId == parentId && it.status != TaskStatus.Trashed }.sortedBy { it.order }

/** Days between [today] and [date] (negative = past). */
fun daysUntil(today: LocalDate, date: LocalDate) = ChronoUnit.DAYS.between(today, date)
