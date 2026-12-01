package com.muthukumar.northstar.domain

import com.muthukumar.northstar.model.Activity
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Activity log is capped so a task document stays small (Firestore rule: ≤ 60). */
const val ACTIVITY_CAP = 50

/** Result of an operation: tasks to write. [undo] restores the previous snapshots exactly. */
data class Change(val writes: List<Task>, val undo: List<Task>, val deletes: List<String> = emptyList(), val undoDeletes: List<String> = emptyList())

/**
 * Pure task operations. Everything time-related is passed in so the rules are testable.
 * Each returns a [Change]; the store applies it optimistically and the UI keeps [Change.undo].
 */
class TaskOps(private val device: String, private val zone: ZoneId = ZoneId.systemDefault()) {

    private fun Task.log(now: Instant, text: String) = copy(activity = (activity + Activity(now, text, device)).takeLast(ACTIVITY_CAP), updatedAt = now)

    fun newId(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(20)

    fun create(task: Task, now: Instant): Change {
        val t = task.copy(id = task.id.ifBlank { newId() }, createdAt = now, updatedAt = now).log(now, "Created")
        return Change(writes = listOf(t), undo = emptyList(), undoDeletes = listOf(t.id))
    }

    /**
     * Edit. Adding a repeat to a task that is already done starts the series right away: the done task
     * stays in the Logbook as the first occurrence and the next one is created, exactly as if it had been
     * completed with the repeat already set (before, the next occurrence only appeared after un-checking
     * and completing the task again).
     */
    fun edit(before: Task, after: Task, now: Instant, what: String = "Edited"): Change {
        val rule = after.recurrence
        val finished = after.status == TaskStatus.Done || after.status == TaskStatus.Skipped
        if (rule != null && before.recurrence == null && finished) {
            val next = nextOccurrence(after, rule, LocalDate.ofInstant(now, zone), now)
                ?: return Change(listOf(after.copy(recurrence = null).log(now, what)), listOf(before))
            return Change(listOf(after.copy(recurrence = null).log(now, what), next), listOf(before), undoDeletes = listOf(next.id))
        }
        return Change(listOf(after.log(now, what)), listOf(before))
    }

    /**
     * Complete. For a recurring task the occurrence is logged as done and the next one is created
     * as a new open task (so the Logbook lists occurrences individually).
     */
    fun complete(task: Task, now: Instant, skip: Boolean = false): Change {
        val today = LocalDate.ofInstant(now, zone)
        val status = if (skip) TaskStatus.Skipped else TaskStatus.Done
        val done = task.copy(status = status, completedAt = now, northStarOn = task.northStarOn, snoozedUntil = null)
            .log(now, if (skip) "Skipped" else "Completed")
        val rule = task.recurrence ?: return Change(listOf(done), listOf(task))
        val doneOccurrence = done.copy(recurrence = null)
        val next = nextOccurrence(task, rule, today, now) ?: return Change(listOf(doneOccurrence), listOf(task))
        return Change(listOf(doneOccurrence, next), listOf(task), undoDeletes = listOf(next.id))
    }

    /** The open task that follows [task] in its series once it is done on [today], or null when the series has ended. */
    private fun nextOccurrence(task: Task, rule: com.muthukumar.northstar.model.Recurrence, today: LocalDate, now: Instant): Task? {
        val nextDue = Recurrences.afterComplete(rule, rule.anchor ?: task.due, today) ?: return null
        val shift = (rule.anchor ?: task.due)?.let { java.time.temporal.ChronoUnit.DAYS.between(it, nextDue) } ?: 0
        return task.copy(
            id = newId(),
            status = TaskStatus.Open, completedAt = null,
            due = nextDue,
            start = task.start?.plusDays(shift),
            deadline = task.deadline?.plusDays(shift),
            checklist = task.checklist.map { it.copy(done = false) },
            recurrence = rule.copy(occurrences = rule.occurrences + 1, anchor = null),
            northStarOn = null, todayOrder = null, snoozedUntil = null, detached = false,
            createdAt = now, updatedAt = now, activity = emptyList(),
        ).log(now, "Repeats " + Recurrences.describe(rule).replaceFirstChar { it.lowercase() })
    }

    fun uncomplete(task: Task, now: Instant): Change =
        Change(listOf(task.copy(status = TaskStatus.Open, completedAt = null).log(now, "Reopened")), listOf(task))

    fun trash(task: Task, now: Instant): Change =
        Change(listOf(task.copy(status = TaskStatus.Trashed, trashedAt = now, trashedFrom = task.status).log(now, "Deleted")), listOf(task))

    fun restore(task: Task, now: Instant): Change =
        Change(listOf(task.copy(status = task.trashedFrom ?: TaskStatus.Open, trashedAt = null, trashedFrom = null).log(now, "Restored")), listOf(task))

    /** Make [task] today's north star; clears it from any other task. */
    fun setNorthStar(task: Task, all: Collection<Task>, today: LocalDate, now: Instant): Change {
        val previous = all.filter { it.northStarOn == today && it.id != task.id }
        val on = task.northStarOn != today
        val writes = previous.map { it.copy(northStarOn = null, updatedAt = now) } +
            task.copy(northStarOn = if (on) today else null, due = if (on && task.due?.isAfter(today) != false) today else task.due).log(now, if (on) "Set as north star" else "Cleared north star")
        return Change(writes, previous + task)
    }

    /** Move overdue tasks to today (the "From earlier → Move all to today" action). */
    fun rollover(tasks: Collection<Task>, today: LocalDate, now: Instant): Change {
        val late = tasks.filter { it.isOpen && it.due?.isBefore(today) == true }
        return Change(late.map { it.copy(due = today).log(now, "Moved to today") }, late.toList())
    }

    /** Purge tasks in Trash for more than 30 days. */
    fun purgeable(tasks: Collection<Task>, now: Instant): List<String> =
        tasks.filter { it.status == TaskStatus.Trashed && it.trashedAt?.plusSeconds(TRASH_DAYS * 86400)?.isBefore(now) == true }.map { it.id }
}
