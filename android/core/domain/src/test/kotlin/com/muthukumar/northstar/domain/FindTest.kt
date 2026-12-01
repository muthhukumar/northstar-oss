package com.muthukumar.northstar.domain

import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.ChecklistItem
import com.muthukumar.northstar.model.Project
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

class FindTest {
    private val today = LocalDate.of(2026, 11, 14)
    private val work = Area("w", "Work")
    private val q4 = Project("q", "Q4 review", areaId = "w")
    private val ctx = FilterQuery.Context(today, listOf(q4), listOf(work))
    private val tasks = listOf(
        Task("a", "Send numbers", priority = 1, due = today.plusDays(2), projectId = "q"),
        Task("b", "Renew passport", priority = 1, deadline = today.plusDays(5), tags = listOf("errands")),
        Task("c", "Water plants", due = today, tags = listOf("home")),
        Task("d", "Old thing", due = today.minusDays(3), notes = "call the landlord"),
        Task("e", "Done thing", status = TaskStatus.Done, priority = 1, due = today),
        Task("f", "Pack", checklist = listOf(ChecklistItem("1", "Passport"))),
    )
    private fun ids(q: String) = FilterQuery.run(q, tasks, ctx).getOrThrow().map { it.id }.toSet()

    @Test fun designExample() {
        assertEquals(setOf("a"), ids("priority:p1 AND due:<=7d AND (@work OR #q4-review)"))
    }

    @Test fun fieldsAndRefs() {
        assertEquals(setOf("a", "b"), ids("p:p1"))
        assertEquals(setOf("e"), ids("p:p1 is:done"))
        assertEquals(setOf("d"), ids("due:overdue"))
        assertEquals(setOf("b", "f"), ids("due:none"))
        assertEquals(setOf("a"), ids("#work"))            // area matches via its project
        assertEquals(setOf("b"), ids("@errands"))
        assertEquals(setOf("c", "d"), ids("due:<=today"))
        assertEquals(setOf("b"), ids("has:deadline"))
        assertEquals(setOf("a", "b", "c"), ids("-due:overdue -has:checklist"))
    }

    @Test fun textSearchesNotesAndChecklist() {
        assertEquals(setOf("d"), ids("landlord"))
        assertEquals(setOf("b", "f"), ids("passport"))
        assertEquals(setOf("c", "f"), ids("\"water plants\" OR pack"))
    }

    @Test fun errorsPointAtTheProblem() {
        val e = runCatching { FilterQuery.parse("priority:p9 AND") }.exceptionOrNull() as FilterQuery.ParseError
        assertTrue(e.message!!.contains("p1 to p4"))
        assertTrue(runCatching { FilterQuery.parse("(due:today") }.isFailure)
        assertTrue(runCatching { FilterQuery.parse("is:sleeping") }.isFailure)
    }

    @Test fun builderRoundTrip() {
        val b = FilterQuery.toBuilder("priority:p1 AND due:<=7d AND -@errands")!!
        assertEquals(3, b.conditions.size)
        assertEquals("priority:p1 AND due:<=7d AND -@errands", b.toText())
        assertNull(FilterQuery.toBuilder("p:p1 AND (@a OR @b)"))   // nested: text only
    }

    @Test fun insights() {
        val z = ZoneOffset.UTC
        fun doneOn(id: String, d: LocalDate, hour: Int = 9) = Task(id, id, status = TaskStatus.Done, areaId = "w",
            completedAt = d.atTime(hour, 0).toInstant(z))
        val history = listOf(
            doneOn("1", today), doneOn("2", today.minusDays(1), 19), doneOn("3", today.minusDays(2)),
            // gap on today-3 (a Wednesday) — a rest day keeps the streak going
            doneOn("4", today.minusDays(4)), doneOn("5", today.minusDays(10)),
        )
        val s = Insights.summarize(history, listOf(work), emptyList(), today, z)
        assertEquals(3, s.streak)
        val rest = Insights.summarize(history, listOf(work), emptyList(), today, z, restDays = setOf(DayOfWeek.WEDNESDAY))
        assertEquals(4, rest.streak)
        assertEquals(12, s.sky.size)
        assertEquals(null, s.sky.last().last())   // Sunday 15th is in the future
        assertEquals(4, s.thisWeek)               // Mon 9 – Sat 14: days 10,12,13,14
        assertEquals(listOf("Work" to 5), s.areas)
        assertEquals(1, s.partsOfDay.first { it.first == "Evening" }.second)
    }
}

class LinksTest {
    @org.junit.Test fun titleLink() {
        org.junit.Assert.assertEquals("https://a.com/x?y=1", Links.titleLink("  https://a.com/x?y=1 "))
        org.junit.Assert.assertEquals("https://www.a.com", Links.titleLink("www.a.com"))
        org.junit.Assert.assertNull(Links.titleLink("Read https://a.com"))
        org.junit.Assert.assertNull(Links.titleLink("a.com"))
    }
    @org.junit.Test fun notes() {
        org.junit.Assert.assertEquals("https://a.com", Links.notesWithLink("https://a.com", ""))
        org.junit.Assert.assertEquals("https://a.com\n\nhi", Links.notesWithLink("https://a.com", "hi"))
        org.junit.Assert.assertEquals("see https://a.com", Links.notesWithLink("https://a.com", "see https://a.com"))
        org.junit.Assert.assertNull(Links.cleanTitle("  \n "))
        org.junit.Assert.assertEquals("A b", Links.cleanTitle(" A\n  b "))
    }
}
