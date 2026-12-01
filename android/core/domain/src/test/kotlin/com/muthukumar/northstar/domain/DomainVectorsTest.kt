package com.muthukumar.northstar.domain

import com.muthukumar.northstar.model.Frequency
import com.muthukumar.northstar.model.MonthDay
import com.muthukumar.northstar.model.Recurrence
import com.muthukumar.northstar.model.RepeatEnd
import com.muthukumar.northstar.model.RepeatMode
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The same vectors the MCP server runs (shared/domain-cases.json), so the phone and the agent
 * cannot drift about what "next" or "Today order" means.
 */
class DomainVectorsTest {
    private val root = Json.parseToJsonElement(File(System.getProperty("domainCases")).readText()).jsonObject
    private val today = LocalDate.parse(root["today"]!!.jsonPrimitive.content)

    private fun JsonObject.str(key: String) = this[key]?.jsonPrimitive?.contentOrNull
    private fun JsonObject.int(key: String) = this[key]?.jsonPrimitive?.intOrNull

    private fun rule(o: JsonObject): Recurrence = Recurrence(
        frequency = Frequency.entries.first { it.name.equals(o.str("freq"), true) },
        interval = o.int("interval") ?: 1,
        mode = if (o.str("mode") == "after") RepeatMode.AfterCompletion else RepeatMode.Schedule,
        weekdays = (o["weekdays"]?.jsonArray ?: emptyList())
            .map { DayOfWeek.of(it.jsonPrimitive.intOrNull!!) }
            .toSet(),
        monthDay = o["monthDay"]?.jsonObject?.let { md ->
            md.int("day")?.let { MonthDay.Day(it) }
                ?: MonthDay.NthWeekday(md.int("n")!!, DayOfWeek.of(md.int("weekday")!!))
        },
        end = o["end"]?.jsonObject?.let { e ->
            e.str("date")?.let { RepeatEnd.OnDate(LocalDate.parse(it)) }
                ?: RepeatEnd.AfterCount(e.int("count")!!)
        } ?: RepeatEnd.Never,
        occurrences = o.int("occurrences") ?: 0,
        anchor = o.str("anchor")?.let(LocalDate::parse),
    )

    @Test fun nextOccurrenceVectors() {
        for (case in root["recurrences"]!!.jsonArray) {
            val c = case.jsonObject
            val anchor = LocalDate.parse(c["anchor"]!!.jsonPrimitive.content)
            val expected = c["next"]?.jsonPrimitive?.contentOrNull?.let(LocalDate::parse)
            assertEquals(c.str("name"), expected, Recurrences.next(rule(c["rule"]!!.jsonObject), anchor))
        }
    }

    @Test fun afterCompletionVectors() {
        for (case in root["afterCompletion"]!!.jsonArray) {
            val c = case.jsonObject
            val due = LocalDate.parse(c["due"]!!.jsonPrimitive.content)
            val completedOn = LocalDate.parse(c["completedOn"]!!.jsonPrimitive.content)
            val expected = c["next"]?.jsonPrimitive?.contentOrNull?.let(LocalDate::parse)
            assertEquals(c.str("name"), expected, Recurrences.afterComplete(rule(c["rule"]!!.jsonObject), due, completedOn))
        }
    }

    @Test fun descriptionVectors() {
        for (case in root["descriptions"]!!.jsonArray) {
            val c = case.jsonObject
            assertEquals(Recurrences.describe(rule(c["rule"]!!.jsonObject)), c.str("text"))
        }
    }

    @Test fun todayOrderVectors() {
        val s = root["selection"]!!.jsonObject
        val tasks = s["tasks"]!!.jsonArray.map { raw ->
            val t = raw.jsonObject
            Task(
                id = t["id"]!!.jsonPrimitive.content,
                title = t.str("title") ?: "",
                status = TaskStatus.of(t.str("status")),
                priority = t.int("priority") ?: 4,
                due = t.str("due")?.let(LocalDate::parse),
                start = t.str("start")?.let(LocalDate::parse),
                deadline = t.str("deadline")?.let(LocalDate::parse),
                evening = t["evening"]?.jsonPrimitive?.booleanOrNull ?: false,
                someday = t["someday"]?.jsonPrimitive?.booleanOrNull ?: false,
                tags = t["tags"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
                northStarOn = t.str("northStarOn")?.let(LocalDate::parse),
                todayOrder = t["todayOrder"]?.jsonPrimitive?.intOrNull?.toDouble(),
                order = t["order"]?.jsonPrimitive?.intOrNull?.toDouble() ?: 0.0,
            )
        }
        val view = todayView(tasks, today)
        val actual = listOfNotNull(view.northStar) + view.fromEarlier + view.today + view.evening + view.comingUp
        val expected = s["expect"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(expected, actual.map { it.id })
    }
}
