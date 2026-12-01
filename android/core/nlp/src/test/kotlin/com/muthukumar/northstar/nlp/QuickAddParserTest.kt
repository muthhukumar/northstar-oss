package com.muthukumar.northstar.nlp

import com.muthukumar.northstar.model.MonthDay
import com.muthukumar.northstar.model.Recurrence
import com.muthukumar.northstar.model.RepeatMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.LocalDate

class QuickAddParserTest {
    private val root = Json.parseToJsonElement(File(System.getProperty("nlpCases")).readText()).jsonObject
    private val today = LocalDate.parse(root["today"]!!.jsonPrimitive.content)
    private val destinations = root["destinations"]!!.jsonArray.map { it.jsonPrimitive.content.lowercase() }.toSet()
    private val parser = QuickAddParser(today) { it.lowercase() in destinations }

    private fun describe(r: Recurrence?): String? = r?.let {
        val base = "${it.frequency.name.lowercase()}:${it.interval}:${if (it.mode == RepeatMode.AfterCompletion) "after" else "schedule"}"
        val extra = when {
            it.weekdays.isNotEmpty() -> ":" + it.weekdays.sortedBy { d -> d.value }.joinToString(",") { d -> d.name }
            it.monthDay is MonthDay.Day -> ":day=" + (it.monthDay as MonthDay.Day).day
            else -> ""
        }
        base + extra
    }

    @Test fun sharedVectors() {
        val failures = mutableListOf<String>()
        for (case in root["cases"]!!.jsonArray) {
            val input = case.jsonObject["input"]!!.jsonPrimitive.content
            val e = case.jsonObject["expect"]!!.jsonObject
            val p = parser.parse(input)
            fun s(k: String) = (e[k] as? JsonPrimitive)?.content
            val expected = listOf(
                s("title"), s("due"), s("time"), s("start"), s("deadline"),
                e["evening"]?.jsonPrimitive?.boolean ?: false, e["someday"]?.jsonPrimitive?.boolean ?: false,
                e["priority"]?.jsonPrimitive?.int, s("destination"),
                (e["tags"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList<String>()), s("repeat"),
            )
            val actual = listOf(
                p.title, p.due?.toString(), p.dueTime?.toString(), p.start?.toString(), p.deadline?.toString(),
                p.evening, p.someday, p.priority, p.destination, p.tags, describe(p.recurrence),
            )
            if (expected != actual) failures += "\"$input\"\n   expected $expected\n   actual   $actual"
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    @Test fun tokensCoverRecognisedText() {
        val p = parser.parse("Pay rent every 1st at 9am #home !p1")
        assertEquals(listOf(TokenKind.Repeat, TokenKind.Time, TokenKind.Destination, TokenKind.Priority), p.tokens.map { it.kind })
        assertEquals("every 1st", p.tokens[0].text)
    }
}
