package com.muthukumar.northstar.data

import com.muthukumar.northstar.model.Activity
import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.Attachment
import com.muthukumar.northstar.model.ChecklistItem
import com.muthukumar.northstar.model.Frequency
import com.muthukumar.northstar.model.Layout
import com.muthukumar.northstar.model.MonthDay
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.ProjectColor
import com.muthukumar.northstar.model.Recurrence
import com.muthukumar.northstar.model.Reminder
import com.muthukumar.northstar.model.RepeatEnd
import com.muthukumar.northstar.model.RepeatMode
import com.muthukumar.northstar.model.SavedFilter
import com.muthukumar.northstar.model.Section
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Hand-written wire format (no reflection, so R8 can't break it). Dates are "yyyy-MM-dd",
 * times "HH:mm", instants go through [Instants] so Firestore can store Timestamps and the JSON
 * export can store ISO strings. Unknown fields are ignored; missing fields fall back to defaults,
 * so older clients and newer documents stay compatible.
 */
class Codec(private val instants: Instants) {

    interface Instants {
        fun write(i: Instant): Any
        fun read(v: Any?): Instant?
    }

    // ------------------------------------------------------------ task
    fun encode(t: Task): Map<String, Any?> = buildMap {
        put("title", t.title)
        put("notes", t.notes)
        put("status", t.status.wire)
        put("priority", t.priority.toLong())
        put("due", t.due?.toString())
        put("dueTime", t.dueTime?.let(::hhmm))
        put("start", t.start?.toString())
        put("deadline", t.deadline?.toString())
        put("evening", t.evening)
        put("someday", t.someday)
        put("areaId", t.areaId)
        put("projectId", t.projectId)
        put("sectionId", t.sectionId)
        put("parentId", t.parentId)
        put("tags", t.tags)
        put("checklist", t.checklist.map { mapOf("id" to it.id, "text" to it.text, "done" to it.done) })
        put("recurrence", t.recurrence?.let(::encodeRule))
        put("reminders", t.reminders.map(::encodeReminder))
        put("snoozedUntil", t.snoozedUntil?.let(instants::write))
        put("order", t.order)
        put("todayOrder", t.todayOrder)
        put("northStarOn", t.northStarOn?.toString())
        put("attachments", t.attachments.map { mapOf("id" to it.id, "name" to it.name, "size" to it.sizeBytes, "mime" to it.mime, "path" to it.storagePath) })
        put("activity", t.activity.map { mapOf("at" to instants.write(it.at), "text" to it.text, "device" to it.device) })
        put("createdAt", instants.write(t.createdAt))
        put("updatedAt", instants.write(t.updatedAt))
        put("completedAt", t.completedAt?.let(instants::write))
        put("trashedAt", t.trashedAt?.let(instants::write))
        put("trashedFrom", t.trashedFrom?.wire)
        put("detached", t.detached)
    }

    fun decodeTask(id: String, m: Map<String, Any?>): Task = Task(
        id = id,
        title = m.str("title") ?: "",
        notes = m.str("notes") ?: "",
        status = TaskStatus.of(m.str("status")),
        priority = (m.num("priority")?.toInt() ?: 4).coerceIn(1, 4),
        due = m.date("due"),
        dueTime = m.time("dueTime"),
        start = m.date("start"),
        deadline = m.date("deadline"),
        evening = m.bool("evening"),
        someday = m.bool("someday"),
        areaId = m.str("areaId"),
        projectId = m.str("projectId"),
        sectionId = m.str("sectionId"),
        parentId = m.str("parentId"),
        tags = m.list("tags").filterIsInstance<String>(),
        checklist = m.maps("checklist").map { ChecklistItem(it.str("id") ?: "", it.str("text") ?: "", it.bool("done")) },
        recurrence = (m["recurrence"] as? Map<*, *>)?.let { decodeRule(it.typed()) },
        reminders = m.maps("reminders").mapNotNull(::decodeReminder),
        snoozedUntil = instants.read(m["snoozedUntil"]),
        order = m.num("order")?.toDouble() ?: 0.0,
        todayOrder = m.num("todayOrder")?.toDouble(),
        northStarOn = m.date("northStarOn"),
        attachments = m.maps("attachments").map { Attachment(it.str("id") ?: "", it.str("name") ?: "", it.num("size")?.toLong() ?: 0, it.str("mime") ?: "", it.str("path")) },
        activity = m.maps("activity").mapNotNull { a -> instants.read(a["at"])?.let { Activity(it, a.str("text") ?: "", a.str("device") ?: "") } },
        createdAt = instants.read(m["createdAt"]) ?: Instant.EPOCH,
        updatedAt = instants.read(m["updatedAt"]) ?: Instant.EPOCH,
        completedAt = instants.read(m["completedAt"]),
        trashedAt = instants.read(m["trashedAt"]),
        trashedFrom = m.str("trashedFrom")?.let(TaskStatus::of),
        detached = m.bool("detached"),
    )

    // ------------------------------------------------------------ recurrence & reminders
    fun encodeRule(r: Recurrence): Map<String, Any?> = mapOf(
        "freq" to r.frequency.name.lowercase(),
        "interval" to r.interval.toLong(),
        "mode" to if (r.mode == RepeatMode.AfterCompletion) "after" else "schedule",
        "weekdays" to r.weekdays.sortedBy { it.value }.map { it.value.toLong() },
        "monthDay" to when (val md = r.monthDay) {
            null -> null
            is MonthDay.Day -> mapOf("day" to md.day.toLong())
            is MonthDay.NthWeekday -> mapOf("n" to md.n.toLong(), "weekday" to md.weekday.value.toLong())
        },
        "end" to when (val e = r.end) {
            RepeatEnd.Never -> null
            is RepeatEnd.OnDate -> mapOf("date" to e.date.toString())
            is RepeatEnd.AfterCount -> mapOf("count" to e.count.toLong())
        },
        "occurrences" to r.occurrences.toLong(),
        "anchor" to r.anchor?.toString(),
    )

    fun decodeRule(m: Map<String, Any?>): Recurrence? {
        val freq = Frequency.entries.firstOrNull { it.name.equals(m.str("freq"), true) } ?: return null
        val md = (m["monthDay"] as? Map<*, *>)?.typed()?.let { x ->
            x.num("day")?.let { MonthDay.Day(it.toInt()) }
                ?: x.num("n")?.let { n -> x.num("weekday")?.let { MonthDay.NthWeekday(n.toInt(), DayOfWeek.of(it.toInt())) } }
        }
        val end = (m["end"] as? Map<*, *>)?.typed()?.let { x ->
            x.date("date")?.let { RepeatEnd.OnDate(it) } ?: x.num("count")?.let { RepeatEnd.AfterCount(it.toInt()) }
        } ?: RepeatEnd.Never
        return Recurrence(
            frequency = freq,
            interval = (m.num("interval")?.toInt() ?: 1).coerceAtLeast(1),
            mode = if (m.str("mode") == "after") RepeatMode.AfterCompletion else RepeatMode.Schedule,
            weekdays = m.list("weekdays").mapNotNull { (it as? Number)?.toInt()?.takeIf { v -> v in 1..7 }?.let(DayOfWeek::of) }.toSet(),
            monthDay = md,
            end = end,
            occurrences = m.num("occurrences")?.toInt() ?: 0,
            anchor = m.date("anchor"),
        )
    }

    private fun encodeReminder(r: Reminder): Map<String, Any?> = when (r) {
        is Reminder.Before -> mapOf("before" to r.minutes.toLong())
        is Reminder.At -> mapOf("date" to r.date.toString(), "time" to hhmm(r.time))
    }

    private fun decodeReminder(m: Map<String, Any?>): Reminder? =
        m.num("before")?.let { Reminder.Before(it.toInt()) }
            ?: m.date("date")?.let { d -> m.time("time")?.let { Reminder.At(d, it) } }

    // ------------------------------------------------------------ structure
    fun encode(a: Area): Map<String, Any?> = mapOf("name" to a.name, "color" to a.color.wire, "order" to a.order)
    fun decodeArea(id: String, m: Map<String, Any?>) = Area(id, m.str("name") ?: "", ProjectColor.of(m.str("color")), m.num("order")?.toDouble() ?: 0.0)

    fun encode(p: Project): Map<String, Any?> = mapOf(
        "name" to p.name, "areaId" to p.areaId, "color" to p.color.wire, "notes" to p.notes, "deadline" to p.deadline?.toString(),
        "sections" to p.sections.map { mapOf("id" to it.id, "name" to it.name, "order" to it.order, "collapsed" to it.collapsed) },
        "order" to p.order, "completed" to p.completed, "layout" to p.layout.name.lowercase(),
    )
    fun decodeProject(id: String, m: Map<String, Any?>) = Project(
        id = id, name = m.str("name") ?: "", areaId = m.str("areaId"), color = ProjectColor.of(m.str("color")), notes = m.str("notes") ?: "",
        deadline = m.date("deadline"),
        sections = m.maps("sections").map { Section(it.str("id") ?: "", it.str("name") ?: "", it.num("order")?.toDouble() ?: 0.0, it.bool("collapsed")) },
        order = m.num("order")?.toDouble() ?: 0.0, completed = m.bool("completed"),
        layout = Layout.entries.firstOrNull { it.name.equals(m.str("layout"), true) } ?: Layout.List,
    )

    fun encode(f: SavedFilter): Map<String, Any?> = mapOf("name" to f.name, "query" to f.query, "order" to f.order)
    fun decodeFilter(id: String, m: Map<String, Any?>) = SavedFilter(id, m.str("name") ?: "", m.str("query") ?: "", m.num("order")?.toDouble() ?: 0.0)

    // ------------------------------------------------------------ helpers
    private fun hhmm(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)
    private fun Map<String, Any?>.str(k: String) = this[k] as? String
    private fun Map<String, Any?>.num(k: String) = this[k] as? Number
    private fun Map<String, Any?>.bool(k: String) = this[k] as? Boolean ?: false
    private fun Map<String, Any?>.list(k: String) = this[k] as? List<*> ?: emptyList<Any?>()
    private fun Map<String, Any?>.maps(k: String) = list(k).mapNotNull { (it as? Map<*, *>)?.typed() }
    private fun Map<String, Any?>.date(k: String) = str(k)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    private fun Map<String, Any?>.time(k: String) = str(k)?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    @Suppress("UNCHECKED_CAST") private fun Map<*, *>.typed() = this as Map<String, Any?>

    companion object {
        /** ISO-8601 strings; used by the demo store, tests and JSON export. */
        val IsoInstants = object : Instants {
            override fun write(i: Instant): Any = i.toString()
            override fun read(v: Any?): Instant? = when (v) {
                is String -> runCatching { Instant.parse(v) }.getOrNull()
                is Instant -> v
                else -> null
            }
        }
    }
}
