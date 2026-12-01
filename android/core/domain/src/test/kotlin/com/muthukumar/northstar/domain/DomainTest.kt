package com.muthukumar.northstar.domain

import com.muthukumar.northstar.model.Frequency
import com.muthukumar.northstar.model.MonthDay
import com.muthukumar.northstar.model.Recurrence
import com.muthukumar.northstar.model.RepeatEnd
import com.muthukumar.northstar.model.RepeatMode
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class DomainTest {
    private val sat = LocalDate.of(2026, 11, 14)
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun monthlyClampsToMonthLength() {
        val r = Recurrence(Frequency.Monthly, monthDay = MonthDay.Day(31))
        assertEquals(d("2027-02-28"), Recurrences.next(r, d("2027-01-31")))
        assertEquals(d("2027-03-31"), Recurrences.next(r, d("2027-02-28")))
    }

    @Test fun weeklyOnSeveralDays() {
        val r = Recurrence(Frequency.Weekly, weekdays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY))
        assertEquals(d("2026-11-19"), Recurrences.next(r, d("2026-11-17")))
        assertEquals(d("2026-11-24"), Recurrences.next(r, d("2026-11-19")))
        val every2 = r.copy(interval = 2)
        assertEquals(d("2026-12-01"), Recurrences.next(every2, d("2026-11-19")))
    }

    @Test fun lastFridayAndEnds() {
        val r = Recurrence(Frequency.Monthly, monthDay = MonthDay.NthWeekday(-1, DayOfWeek.FRIDAY))
        assertEquals(d("2026-12-25"), Recurrences.next(r, d("2026-11-27")))
        assertNull(Recurrences.next(r.copy(end = RepeatEnd.OnDate(d("2026-12-01"))), d("2026-11-27")))
        assertNull(Recurrences.next(r.copy(end = RepeatEnd.AfterCount(3), occurrences = 2), d("2026-11-27")))
    }

    @Test fun lateCompletionSkipsMissedOccurrences() {
        val daily = Recurrence(Frequency.Daily)
        assertEquals(sat, Recurrences.afterComplete(daily, d("2026-11-07"), sat))
        val after = Recurrence(Frequency.Daily, interval = 3, mode = RepeatMode.AfterCompletion)
        assertEquals(d("2026-11-17"), Recurrences.afterComplete(after, d("2026-11-01"), sat))
    }

    @Test fun completingRecurringCreatesNextOccurrence() {
        val ops = TaskOps("test", ZoneOffset.UTC)
        val t = Task("a", "Run", due = sat, recurrence = Recurrence(Frequency.Weekly), deadline = sat.plusDays(1))
        val ch = ops.complete(t, sat.atTime(10, 0).toInstant(ZoneOffset.UTC))
        assertEquals(2, ch.writes.size)
        assertEquals(TaskStatus.Done, ch.writes[0].status)
        assertNull(ch.writes[0].recurrence)
        val next = ch.writes[1]
        assertEquals(sat.plusWeeks(1), next.due)
        assertEquals(sat.plusWeeks(1).plusDays(1), next.deadline)
        assertEquals(listOf(next.id), ch.undoDeletes)
    }

    @Test fun todayGroups() {
        val now = Instant.EPOCH
        val tasks = listOf(
            Task("late", "Late", due = sat.minusDays(2), createdAt = now),
            Task("today", "Today", due = sat),
            Task("eve", "Evening", due = sat, evening = true),
            Task("dl", "Deadline soon", deadline = sat.plusDays(2), areaId = "x"),
            Task("dlFar", "Deadline far", deadline = sat.plusDays(3), areaId = "x"),
            Task("hidden", "Starts later", due = sat, start = sat.plusDays(1)),
            Task("ns", "North star", due = sat.plusDays(4), northStarOn = sat),
            Task("done", "Done", due = sat, status = TaskStatus.Done),
            Task("parked", "Someday", due = sat, someday = true),
        )
        val v = todayView(tasks, sat)
        assertEquals("ns", v.northStar?.id)
        assertEquals(listOf("late"), v.fromEarlier.map { it.id })
        assertEquals(listOf("today"), v.today.map { it.id })
        assertEquals(listOf("eve"), v.evening.map { it.id })
        assertEquals(listOf("dl"), v.comingUp.map { it.id })
    }

    @Test fun upcomingListsFourteenDaysThenWeeks() {
        val groups = upcomingView(listOf(Task("a", "A", due = sat.plusDays(20)), Task("b", "B", start = sat.plusDays(3))), sat)
        assertEquals(14, groups.count { it is UpcomingGroup.Day })
        assertTrue(groups.filterIsInstance<UpcomingGroup.Day>().first { it.date == sat.plusDays(3) }.tasks.any { it.id == "b" })
        assertTrue(groups.filterIsInstance<UpcomingGroup.Week>().any { g -> g.tasks.any { it.id == "a" } })
    }

    @Test fun movingOneOccurrenceKeepsTheSeries() {
        val ops = TaskOps("test", ZoneOffset.UTC)
        val weekly = Recurrence(Frequency.Weekly)
        // Series lands on Mondays; this one was moved to Wednesday with "this occurrence only".
        val t = Task("w", "Bins", due = d("2026-11-18"), recurrence = weekly.copy(anchor = d("2026-11-16")))
        val change = ops.complete(t, Instant.parse("2026-11-18T10:00:00Z"))
        val next = change.writes.single { it.id != "w" }
        assertEquals(d("2026-11-23"), next.due)
        assertNull(next.recurrence!!.anchor)
        // Without the anchor ("this and future") the series follows the new date.
        val moved = ops.complete(t.copy(recurrence = weekly), Instant.parse("2026-11-18T10:00:00Z")).writes.single { it.id != "w" }
        assertEquals(d("2026-11-25"), moved.due)
    }

    @Test fun reminderInstants() {
        val zone = ZoneOffset.UTC
        val nine = java.time.LocalTime.of(9, 0)
        val now = Instant.parse("2026-11-14T08:00:00Z")
        val timed = Task("a", "Call", due = sat, dueTime = java.time.LocalTime.of(14, 30),
            reminders = listOf(com.muthukumar.northstar.model.Reminder.Before(0), com.muthukumar.northstar.model.Reminder.Before(60)))
        val untimed = Task("b", "Pay rent", due = sat.plusDays(1), reminders = listOf(com.muthukumar.northstar.model.Reminder.Before(0)))
        val past = Task("c", "Old", due = sat, dueTime = java.time.LocalTime.of(7, 0), reminders = listOf(com.muthukumar.northstar.model.Reminder.Before(0)))
        val done = timed.copy(id = "d", status = TaskStatus.Done)
        val alarms = Reminders.alarms(listOf(timed, untimed, past, done), now, nine, zone, sat)
        assertEquals(listOf("2026-11-14T13:30:00Z", "2026-11-14T14:30:00Z", "2026-11-15T09:00:00Z"), alarms.map { it.at.toString() })
        // A snooze replaces anything earlier than it.
        val snoozed = timed.copy(snoozedUntil = Instant.parse("2026-11-14T14:00:00Z"))
        assertEquals(listOf("a|b0", "a|snooze"), Reminders.alarms(listOf(snoozed), now, nine, zone, sat).map { it.key }.sorted())
    }

    @Test fun addingRepeatToADoneTaskStartsTheSeries() {
        val ops = TaskOps("test", ZoneOffset.UTC)
        val now = Instant.parse("2026-11-14T10:00:00Z")
        val done = Task("t1", "Water plants", status = TaskStatus.Done, due = sat, completedAt = now)
        val rule = Recurrence(Frequency.Daily, end = RepeatEnd.AfterCount(3))
        val ch = ops.edit(done, done.copy(recurrence = rule), now, "Repeat changed")
        assertEquals(2, ch.writes.size)
        val (occurrence, next) = ch.writes
        assertEquals(TaskStatus.Done, occurrence.status)
        assertNull(occurrence.recurrence)
        assertEquals(TaskStatus.Open, next.status)
        assertEquals(d("2026-11-15"), next.due)
        assertEquals(1, next.recurrence!!.occurrences)
        assertEquals(listOf(next.id), ch.undoDeletes)
        // An open task just gets the rule; nothing is created.
        val open = done.copy(status = TaskStatus.Open, completedAt = null)
        assertEquals(1, ops.edit(open, open.copy(recurrence = rule), now).writes.size)
    }
}
