package com.muthukumar.northstar.data

import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.ChecklistItem
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.Section
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class TransferTest {
    private val today = LocalDate.of(2026, 11, 14)
    private val now = Instant.parse("2026-11-14T10:00:00Z")
    private var n = 0
    private val ids = { "id${n++}" }
    private val empty = Transfer.Data(emptyList(), emptyList(), emptyList(), emptyList())

    private val sample = Transfer.Data(
        tasks = listOf(
            Task("t1", "Pay rent, \"now\"", notes = "line1\nline2", priority = 1, due = today, dueTime = LocalTime.of(9, 0), projectId = "p1", sectionId = "s1",
                tags = listOf("home"), checklist = listOf(ChecklistItem("c1", "bank", true)), createdAt = now),
            Task("t2", "Done thing", status = TaskStatus.Done, completedAt = now, createdAt = now),
        ),
        areas = listOf(Area("a1", "Home")),
        projects = listOf(Project("p1", "Flat", areaId = "a1", sections = listOf(Section("s1", "Bills")))),
        filters = emptyList(),
    )

    @Test fun jsonRoundTripKeepsIds() {
        val json = Transfer.exportJson(sample, now)
        val plan = Transfer.plan(json, "backup.json", empty, today, now, ids)
        assertEquals(Transfer.Source.Northstar, plan.source)
        assertEquals(sample.tasks.map { it.id }.toSet(), plan.tasks.map { it.id }.toSet())
        val t = plan.tasks.first { it.id == "t1" }
        assertEquals(sample.tasks[0].copy(activity = t.activity, updatedAt = t.updatedAt), t)
        assertEquals("Bills", plan.projects.single().sections.single().name)
    }

    @Test fun csvRoundTrip() {
        val csv = Transfer.exportCsv(sample, ZoneOffset.UTC)
        val plan = Transfer.plan(csv, "tasks.csv", empty, today, now, ids)
        assertEquals(Transfer.Source.NorthstarCsv, plan.source)
        val t = plan.tasks.first { it.title.startsWith("Pay") }
        assertEquals("Pay rent, \"now\"", t.title)
        assertEquals("line1\nline2", t.notes)
        assertEquals(1, t.priority)
        assertEquals(LocalTime.of(9, 0), t.dueTime)
        assertEquals("Flat", plan.projects.single().name)
        assertEquals("Home", plan.areas.single().name)
        assertEquals(plan.projects.single().sections.single().id, t.sectionId)
        assertEquals(listOf("bank"), t.checklist.map { it.text })
        assertEquals(1, plan.doneCount)
    }

    @Test fun todoist() {
        val csv = """
            TYPE,CONTENT,DESCRIPTION,PRIORITY,INDENT,AUTHOR,RESPONSIBLE,DATE,DATE_LANG,TIMEZONE
            section,Errands,,,,,,,,
            task,Buy milk @shop,2 litres,4,1,me,,2026-11-15,en,UTC
            task,Skimmed,,1,2,me,,,en,UTC
            task,Call bank,,1,1,me,,,en,UTC
        """.trimIndent()
        val plan = Transfer.plan(csv, "Groceries.csv", empty, today, now, ids)
        assertEquals(Transfer.Source.Todoist, plan.source)
        val milk = plan.tasks.first { it.title == "Buy milk" }
        assertEquals(listOf("shop"), milk.tags)
        assertEquals(1, milk.priority)
        assertEquals(LocalDate.of(2026, 11, 15), milk.due)
        assertEquals(milk.id, plan.tasks.first { it.title == "Skimmed" }.parentId)
        assertEquals("Errands", plan.projects.single().sections.single().name)
    }

    @Test fun tickTick() {
        val csv = "\"Date: 2026-11-14+0000\"\n\"Version: 7.1\"\n" +
            "\"Folder Name\",\"List Name\",\"Title\",\"Kind\",\"Tags\",\"Content\",\"Is Check list\",\"Start Date\",\"Due Date\",\"Reminder\",\"Repeat\",\"Priority\",\"Status\",\"Created Time\",\"Completed Time\"\n" +
            "\"Life\",\"Garden\",\"Plant bulbs\",\"CHECKLIST\",\"outside\",\"▪[ ] tulips\n▪[x] dig\",\"Y\",\"\",\"2026-11-20T00:00:00+0000\",\"\",\"\",\"5\",\"0\",\"2026-11-01T10:00:00+0000\",\"\"\n" +
            "\"\",\"Inbox\",\"Old one\",\"TEXT\",\"\",\"\",\"N\",\"\",\"\",\"\",\"\",\"0\",\"2\",\"2026-10-01T10:00:00+0000\",\"2026-10-02T10:00:00+0000\"\n"
        val plan = Transfer.plan(csv, "ticktick.csv", empty, today, now, ids)
        assertEquals(Transfer.Source.TickTick, plan.source)
        val bulbs = plan.tasks.first { it.title == "Plant bulbs" }
        assertEquals(listOf("tulips", "dig"), bulbs.checklist.map { it.text })
        assertEquals(LocalDate.of(2026, 11, 20), bulbs.due)
        assertEquals(null, bulbs.dueTime)
        assertEquals(1, bulbs.priority)
        assertEquals("Garden", plan.projects.single().name)
        assertEquals("Life", plan.areas.single().name)
        val old = plan.tasks.first { it.title == "Old one" }
        assertEquals(TaskStatus.Done, old.status)
        assertEquals(null, old.projectId)
    }

    @Test fun textListUsesQuickAddLanguage() {
        val text = """
            # Trip
            ## Before
            - [ ] Book hotel tomorrow !p1
              - [ ] compare prices
            - [x] Renew passport
            > check expiry
            Groceries:
            * Eggs @shop
        """.trimIndent()
        val existing = empty.copy(projects = listOf(Project("px", "groceries")))
        val plan = Transfer.plan(text, "list.md", existing, today, now, ids)
        assertEquals(Transfer.Source.Text, plan.source)
        val hotel = plan.tasks.first { it.title == "Book hotel" }
        assertEquals(today.plusDays(1), hotel.due)
        assertEquals(1, hotel.priority)
        assertEquals(listOf("compare prices"), hotel.checklist.map { it.text })
        val trip = plan.projects.single()
        assertEquals("Trip", trip.name)
        assertEquals(trip.sections.single().id, hotel.sectionId)
        val passport = plan.tasks.first { it.title == "Renew passport" }
        assertEquals(TaskStatus.Done, passport.status)
        assertEquals("check expiry", passport.notes)
        // "Groceries:" reuses the existing project (case-insensitive), no duplicate.
        assertEquals("px", plan.tasks.first { it.title == "Eggs" }.projectId)
        assertEquals(listOf("shop"), plan.tasks.first { it.title == "Eggs" }.tags)
    }

    @Test fun markdownExportReadsBackAsText() {
        val md = Transfer.exportMarkdown(sample, today)
        assertTrue(md.contains("## Home") && md.contains("### Flat") && md.contains("**Bills**"))
        val plan = Transfer.plan(md, "export.md", empty, today, now, ids)
        assertTrue(plan.tasks.any { it.title.startsWith("Pay rent") })
    }
}
