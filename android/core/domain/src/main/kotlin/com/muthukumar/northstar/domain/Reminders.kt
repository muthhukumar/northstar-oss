package com.muthukumar.northstar.domain

import com.muthukumar.northstar.model.Reminder
import com.muthukumar.northstar.model.Task
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** When reminders fire. Pure, so the scheduler, the boot receiver and tests agree. */
object Reminders {

    /** One alarm the device should hold. [key] is stable across recomputes so alarms can be diffed. */
    data class Alarm(val key: String, val taskId: String, val at: Instant, val title: String, val body: String)

    /**
     * Instant for one reminder. Before(n) counts back from the due date + time; with no time it is
     * relative to [defaultTime] on the due day. Returns null when there is nothing to anchor to.
     */
    fun instantOf(r: Reminder, task: Task, defaultTime: LocalTime, zone: ZoneId): Instant? = when (r) {
        is Reminder.At -> r.date.atTime(r.time).atZone(zone).toInstant()
        is Reminder.Before -> task.due?.let { d -> d.atTime(task.dueTime ?: defaultTime).atZone(zone).toInstant().minusSeconds(r.minutes * 60L) }
    }

    /** Every future alarm for these tasks: open, not someday, reminders after [now], plus a pending snooze. */
    fun alarms(tasks: Collection<Task>, now: Instant, defaultTime: LocalTime, zone: ZoneId, today: LocalDate): List<Alarm> =
        tasks.filter { it.isOpen && !it.someday }.flatMap { t ->
            val body = bodyFor(t, today)
            val snooze = t.snoozedUntil?.takeIf { it.isAfter(now) }
            val fromRules = t.reminders.mapNotNull { r ->
                instantOf(r, t, defaultTime, zone)?.takeIf { it.isAfter(now) }?.let { Alarm(keyOf(t.id, r), t.id, it, t.title, body) }
            }
            // A pending snooze replaces any rule that would fire before it, so the same reminder doesn't nag twice.
            if (snooze != null) fromRules.filter { it.at.isAfter(snooze) } + Alarm("${t.id}|snooze", t.id, snooze, t.title, body)
            else fromRules
        }.sortedBy { it.at }

    fun keyOf(taskId: String, r: Reminder) = when (r) {
        is Reminder.Before -> "$taskId|b${r.minutes}"
        is Reminder.At -> "$taskId|a${r.date}T${r.time}"
    }

    private fun bodyFor(t: Task, today: LocalDate): String = when {
        t.due == null -> "Reminder"
        t.dueTime != null -> DateLabels.relative(t.due!!, today) + " at " + DateLabels.time(t.dueTime!!)
        else -> "Due " + DateLabels.relative(t.due!!, today).replaceFirstChar { it.lowercase() }
    }

    /** Short label for a reminder in the UI. */
    fun describe(r: Reminder, task: Task, today: LocalDate): String = when (r) {
        is Reminder.At -> DateLabels.relative(r.date, today) + " " + DateLabels.time(r.time)
        is Reminder.Before -> when {
            r.minutes == 0 -> if (task.dueTime != null) "At ${DateLabels.time(task.dueTime!!)}" else "Morning of"
            r.minutes < 60 -> "${r.minutes} min before"
            r.minutes % 1440 == 0 -> (r.minutes / 1440).let { if (it == 1) "1 day before" else "$it days before" }
            r.minutes % 60 == 0 -> (r.minutes / 60).let { if (it == 1) "1 hour before" else "$it hours before" }
            else -> "${r.minutes} min before"
        }
    }
}
