package com.muthukumar.northstar.data

import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.ChecklistItem
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.SavedFilter
import com.muthukumar.northstar.model.Section
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import com.muthukumar.northstar.nlp.QuickAddParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Export (JSON = full backup, CSV = spreadsheet, Markdown = readable) and import
 * (Northstar JSON, Todoist CSV, TickTick CSV, Northstar CSV, plain text / Markdown checklists).
 * Pure: no Android, no store. Import returns a [Plan] the UI previews before applying.
 */
object Transfer {
    private val codec = Codec(Codec.IsoInstants)
    private val json = Json { prettyPrint = true }

    data class Data(val tasks: List<Task>, val areas: List<Area>, val projects: List<Project>, val filters: List<SavedFilter>)

    // ================================================================ export

    fun exportJson(d: Data, now: Instant): String {
        fun withId(id: String, m: Map<String, Any?>) = toJson(mapOf("id" to id) + m)
        val root = JsonObject(mapOf(
            "app" to JsonPrimitive("northstar"),
            "format" to JsonPrimitive(1),
            "exportedAt" to JsonPrimitive(now.toString()),
            "areas" to JsonArray(d.areas.map { withId(it.id, codec.encode(it)) }),
            "projects" to JsonArray(d.projects.map { withId(it.id, codec.encode(it)) }),
            "filters" to JsonArray(d.filters.map { withId(it.id, codec.encode(it)) }),
            "tasks" to JsonArray(d.tasks.sortedBy { it.createdAt }.map { withId(it.id, codec.encode(it)) }),
        ))
        return json.encodeToString(JsonElement.serializer(), root)
    }

    private val csvColumns = listOf("title", "status", "priority", "due", "time", "start", "deadline", "evening", "someday",
        "area", "project", "section", "tags", "repeat", "notes", "checklist", "created", "completed")

    fun exportCsv(d: Data, zone: ZoneId): String {
        val projects = d.projects.associateBy { it.id }
        val areas = d.areas.associateBy { it.id }
        val rows = d.tasks.filter { it.status != TaskStatus.Trashed }.sortedBy { it.createdAt }.map { t ->
            val p = t.projectId?.let(projects::get)
            listOf(
                t.title, t.status.wire, if (t.priority < 4) "p${t.priority}" else "", t.due?.toString().orEmpty(), t.dueTime?.toString().orEmpty(),
                t.start?.toString().orEmpty(), t.deadline?.toString().orEmpty(), if (t.evening) "yes" else "", if (t.someday) "yes" else "",
                (t.areaId ?: p?.areaId)?.let(areas::get)?.name.orEmpty(), p?.name.orEmpty(),
                p?.sections?.firstOrNull { it.id == t.sectionId }?.name.orEmpty(), t.tags.joinToString(" "),
                t.recurrence?.let { com.muthukumar.northstar.domain.Recurrences.describe(it) }.orEmpty(), t.notes,
                t.checklist.joinToString("\n") { (if (it.done) "[x] " else "[ ] ") + it.text },
                t.createdAt.atZone(zone).toLocalDateTime().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                t.completedAt?.atZone(zone)?.toLocalDateTime()?.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).orEmpty(),
            )
        }
        return (listOf(csvColumns) + rows).joinToString("\r\n") { r -> r.joinToString(",") { csvCell(it) } } + "\r\n"
    }

    fun exportMarkdown(d: Data, today: LocalDate): String = buildString {
        val open = d.tasks.filter { it.isOpen && it.parentId == null }
        val subtasks = d.tasks.filter { it.isOpen && it.parentId != null }.groupBy { it.parentId }
        appendLine("# Northstar")
        appendLine()
        appendLine("_Exported ${today}_")
        fun line(t: Task, indent: String = "") {
            val meta = listOfNotNull(
                t.due?.let { "due $it" + (t.dueTime?.let { tm -> " $tm" } ?: "") },
                t.deadline?.let { "by $it" },
                t.recurrence?.let { com.muthukumar.northstar.domain.Recurrences.describe(it).lowercase() },
                if (t.priority < 4) "!p${t.priority}" else null,
            ) + t.tags.map { "@$it" }
            append(indent).append("- [ ] ").append(t.title)
            if (meta.isNotEmpty()) append(" — ").append(meta.joinToString(" · "))
            appendLine()
            t.notes.lines().filter { it.isNotBlank() }.forEach { append(indent).append("  > ").appendLine(it) }
            t.checklist.forEach { append(indent).append("  - [").append(if (it.done) "x" else " ").append("] ").appendLine(it.text) }
            subtasks[t.id].orEmpty().forEach { line(it, "$indent  ") }
        }
        fun block(title: String, level: Int, tasks: List<Task>) {
            if (tasks.isEmpty()) return
            appendLine(); appendLine("#".repeat(level) + " " + title); appendLine()
            tasks.sortedBy { it.order }.forEach { line(it) }
        }
        block("Inbox", 2, open.filter { it.isInbox })
        val loose = open.filter { !it.isInbox && it.areaId == null && it.projectId == null }
        block("No project", 2, loose)
        val areaIds = d.areas.sortedBy { it.order }.map { it.id as String? } + listOf(null)
        for (aid in areaIds) {
            val area = d.areas.firstOrNull { it.id == aid }
            val projects = d.projects.filter { it.areaId == aid && !it.completed }.sortedBy { it.order }
            val areaTasks = if (aid == null) emptyList() else open.filter { it.areaId == aid && it.projectId == null }
            if (projects.none { p -> open.any { it.projectId == p.id } } && areaTasks.isEmpty()) continue
            if (area != null) { appendLine(); appendLine("## ${area.name}") }
            areaTasks.sortedBy { it.order }.forEach { if (it == areaTasks.first()) appendLine(); line(it) }
            for (p in projects) {
                val pt = open.filter { it.projectId == p.id }
                if (pt.isEmpty()) continue
                appendLine(); appendLine((if (area != null) "### " else "## ") + p.name)
                if (p.notes.isNotBlank()) { appendLine(); p.notes.lines().forEach { appendLine("> $it") } }
                val bySection = pt.groupBy { it.sectionId }
                bySection[null].orEmpty().sortedBy { it.order }.also { if (it.isNotEmpty()) appendLine() }.forEach { line(it) }
                p.sections.sortedBy { it.order }.forEach { s ->
                    val st = bySection[s.id].orEmpty()
                    if (st.isNotEmpty()) { appendLine(); appendLine("**${s.name}**"); appendLine(); st.sortedBy { it.order }.forEach { line(it) } }
                }
            }
        }
    }

    // ================================================================ import

    enum class Source(val label: String) { Northstar("Northstar backup"), NorthstarCsv("Northstar CSV"), Todoist("Todoist CSV"), TickTick("TickTick CSV"), Text("Text list") }

    /** What an import would add. Nothing is written until the user confirms. */
    data class Plan(
        val source: Source,
        val tasks: List<Task>,
        val areas: List<Area>,
        val projects: List<Project>,
        val filters: List<SavedFilter> = emptyList(),
        /** Rows we couldn't read (shown, never silently dropped). */
        val skipped: Int = 0,
    ) {
        val openCount get() = tasks.count { it.isOpen }
        val doneCount get() = tasks.count { !it.isOpen }
    }

    class ImportError(message: String) : Exception(message)

    /**
     * Detects the format and builds a plan. [existing] lets projects/areas with the same name be reused
     * instead of duplicated. [newId] makes ids for everything new.
     */
    fun plan(text: String, fileName: String?, existing: Data, today: LocalDate, now: Instant, newId: () -> String): Plan {
        val trimmed = text.removePrefix("﻿").trim()
        if (trimmed.isEmpty()) throw ImportError("The file is empty.")
        if (trimmed.startsWith("{")) return planJson(trimmed, existing)
        val name = fileName.orEmpty().lowercase()
        if (name.endsWith(".csv") || looksLikeCsv(trimmed)) {
            val rows = parseCsv(trimmed)
            val headerAt = rows.indexOfFirst { r -> r.any { it.equals("TYPE", true) } && r.any { it.equals("CONTENT", true) } }
            if (headerAt >= 0) return planTodoist(rows.drop(headerAt), existing, now, newId)
            val tick = rows.indexOfFirst { r -> r.any { it == "List Name" } && r.any { it == "Title" } }
            if (tick >= 0) return planTickTick(rows.drop(tick), existing, now, newId)
            if (rows.firstOrNull()?.firstOrNull() == "title") return planOwnCsv(rows, existing, now, newId)
            throw ImportError("This CSV isn't one we know. Northstar reads Todoist and TickTick exports, and its own CSV.")
        }
        return planText(trimmed, existing, today, now, newId)
    }

    private fun looksLikeCsv(t: String): Boolean {
        val first = t.lineSequence().first()
        return first.count { it == ',' } >= 3 && !first.trimStart().startsWith("-")
    }

    // ---------------------------------------------------------------- Northstar JSON (full backup)

    private fun planJson(text: String, existing: Data): Plan {
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrElse { throw ImportError("This JSON file couldn't be read.") }
        if ((root["app"] as? JsonPrimitive)?.content != "northstar") throw ImportError("This JSON isn't a Northstar backup.")
        fun objs(k: String) = (root[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let { o -> fromJson(o) as Map<String, Any?> } }
        var skipped = 0
        fun <T> each(k: String, f: (String, Map<String, Any?>) -> T): List<T> = objs(k).mapNotNull { m ->
            val id = m["id"] as? String
            if (id.isNullOrBlank()) { skipped++; null } else runCatching { f(id, m) }.getOrElse { skipped++; null }
        }
        // A backup restores by id: same id = replace, so importing twice doesn't duplicate.
        return Plan(
            Source.Northstar,
            tasks = each("tasks", codec::decodeTask).filter { it.title.isNotBlank() },
            areas = each("areas", codec::decodeArea),
            projects = each("projects", codec::decodeProject),
            filters = each("filters", codec::decodeFilter).filter { f -> existing.filters.none { it.id == f.id } },
            skipped = skipped,
        )
    }

    // ---------------------------------------------------------------- shared builder for CSV/text sources

    private class Builder(val existing: Data, val now: Instant, val newId: () -> String) {
        val areas = mutableListOf<Area>()
        val projects = mutableListOf<Project>()
        val tasks = mutableListOf<Task>()
        var skipped = 0
        private var order = 0.0

        fun area(name: String): Area? {
            val n = name.trim().ifEmpty { return null }
            return (existing.areas + areas).firstOrNull { it.name.equals(n, true) }
                ?: Area(newId(), n, order = (existing.areas.maxOfOrNull { it.order } ?: 0.0) + areas.size + 1).also { areas += it }
        }
        fun project(name: String, areaId: String? = null): Project? {
            val n = name.trim().ifEmpty { return null }
            if (n.equals("inbox", true)) return null
            return (existing.projects + projects).firstOrNull { it.name.equals(n, true) && !it.completed }
                ?: Project(newId(), n, areaId = areaId, order = (existing.projects.maxOfOrNull { it.order } ?: 0.0) + projects.size + 1).also { projects += it }
        }
        fun section(p: Project, name: String): String? {
            val n = name.trim().ifEmpty { return null }
            val i = projects.indexOfFirst { it.id == p.id }
            val cur = if (i >= 0) projects[i] else (existing.projects.firstOrNull { it.id == p.id } ?: return null)
            cur.sections.firstOrNull { it.name.equals(n, true) }?.let { return it.id }
            val s = Section(newId(), n, order = cur.sections.size.toDouble())
            val updated = cur.copy(sections = cur.sections + s)
            if (i >= 0) projects[i] = updated else projects += updated
            return s.id
        }
        fun add(t: Task): Task {
            val task = t.copy(id = newId(), createdAt = t.createdAt.takeIf { it != Instant.EPOCH } ?: now, updatedAt = now, order = order++)
            tasks += task
            return task
        }
        fun plan(source: Source) = Plan(source, tasks, areas, projects, skipped = skipped)
    }

    // ---------------------------------------------------------------- Todoist CSV
    // Columns: TYPE,CONTENT,DESCRIPTION,PRIORITY,INDENT,AUTHOR,RESPONSIBLE,DATE,DATE_LANG,TIMEZONE,…
    // One file per project; TYPE=section starts a section, INDENT 2+ = subtask. Priority 4 = most urgent.

    private fun planTodoist(rows: List<List<String>>, existing: Data, now: Instant, newId: () -> String): Plan {
        val h = rows.first().map { it.trim().uppercase() }
        fun col(r: List<String>, name: String) = h.indexOf(name).takeIf { it >= 0 }?.let { r.getOrNull(it) }?.trim().orEmpty()
        val b = Builder(existing, now, newId)
        var section: String? = null
        val parents = mutableMapOf<Int, String>()
        // Todoist exports one project per file; the UI names it after the file (see [renameProject]).
        val project = b.project(TODOIST_PROJECT)
        for (r in rows.drop(1)) {
            if (r.all { it.isBlank() }) continue
            val content = col(r, "CONTENT")
            when (col(r, "TYPE").lowercase()) {
                "section" -> section = project?.let { b.section(it, content) }
                "task" -> {
                    if (content.isBlank()) { b.skipped++; continue }
                    val indent = col(r, "INDENT").toIntOrNull() ?: 1
                    val (title, tags) = splitLabels(content)
                    val due = parseLooseDate(col(r, "DATE"))
                    val t = b.add(Task(
                        id = "", title = title, notes = col(r, "DESCRIPTION"),
                        priority = when (col(r, "PRIORITY")) { "4" -> 1; "3" -> 2; "2" -> 3; else -> 4 },
                        due = due?.first, dueTime = due?.second, tags = tags,
                        projectId = project?.id, sectionId = section,
                        parentId = if (indent > 1) parents[indent - 1] else null,
                    ))
                    parents[indent] = t.id
                }
                "note", "" -> Unit
                else -> b.skipped++
            }
        }
        return b.plan(Source.Todoist)
    }

    const val TODOIST_PROJECT = "Todoist import"

    /** Todoist files carry no project name; the UI renames the placeholder to the file name. */
    fun renameProject(plan: Plan, from: String, to: String): Plan =
        plan.copy(projects = plan.projects.map { if (it.name == from) it.copy(name = to) else it })

    // ---------------------------------------------------------------- TickTick CSV
    // Starts with a few info lines, then: "Folder Name","List Name","Title","Kind","Tags","Content","Is Check list",
    // "Start Date","Due Date","Reminder","Repeat","Priority","Status","Created Time","Completed Time",…
    // Priority 5 high, 3 medium, 1 low. Status 0 open, 1/2 done.

    private fun planTickTick(rows: List<List<String>>, existing: Data, now: Instant, newId: () -> String): Plan {
        val h = rows.first().map { it.trim() }
        fun col(r: List<String>, name: String) = h.indexOf(name).takeIf { it >= 0 }?.let { r.getOrNull(it) }?.trim().orEmpty()
        val b = Builder(existing, now, newId)
        for (r in rows.drop(1)) {
            if (r.all { it.isBlank() }) continue
            val title = col(r, "Title")
            if (title.isBlank()) { b.skipped++; continue }
            val area = b.area(col(r, "Folder Name"))
            val project = b.project(col(r, "List Name"), area?.id)
            val content = col(r, "Content")
            val isChecklist = col(r, "Is Check list").equals("Y", true) || col(r, "Kind").equals("CHECKLIST", true)
            val checklist = if (isChecklist) content.lines().mapNotNull { l ->
                val m = Regex("""^\s*[▪•\-*]?\s*\[( |x|X)?]\s*(.+)$""").find(l) ?: return@mapNotNull null
                ChecklistItem(newId(), m.groupValues[2].trim(), m.groupValues[1].equals("x", true))
            } else emptyList()
            val due = parseLooseDate(col(r, "Due Date"))
            val start = parseLooseDate(col(r, "Start Date"))
            val done = col(r, "Status").let { it == "1" || it == "2" }
            val completed = parseLooseInstant(col(r, "Completed Time"))
            b.add(Task(
                id = "", title = title, notes = if (checklist.isNotEmpty()) "" else content,
                priority = when (col(r, "Priority")) { "5" -> 1; "3" -> 2; "1" -> 3; else -> 4 },
                due = due?.first, dueTime = due?.second, start = start?.first?.takeIf { it != due?.first },
                tags = col(r, "Tags").split(',', ' ').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() },
                projectId = project?.id, areaId = if (project == null) area?.id else null, checklist = checklist,
                status = if (done) TaskStatus.Done else TaskStatus.Open,
                completedAt = if (done) completed ?: now else null,
                createdAt = parseLooseInstant(col(r, "Created Time")) ?: Instant.EPOCH,
            ))
        }
        return b.plan(Source.TickTick)
    }

    // ---------------------------------------------------------------- Northstar CSV (round-trip of exportCsv)

    private fun planOwnCsv(rows: List<List<String>>, existing: Data, now: Instant, newId: () -> String): Plan {
        val h = rows.first()
        fun col(r: List<String>, name: String) = h.indexOf(name).takeIf { it >= 0 }?.let { r.getOrNull(it) }.orEmpty()
        val b = Builder(existing, now, newId)
        for (r in rows.drop(1)) {
            val title = col(r, "title").trim()
            if (title.isEmpty()) { if (r.any { it.isNotBlank() }) b.skipped++; continue }
            val area = b.area(col(r, "area"))
            val project = b.project(col(r, "project"), area?.id)
            val status = TaskStatus.of(col(r, "status")).takeIf { it != TaskStatus.Trashed } ?: TaskStatus.Open
            b.add(Task(
                id = "", title = title, notes = col(r, "notes"), status = status,
                priority = col(r, "priority").removePrefix("p").toIntOrNull()?.coerceIn(1, 4) ?: 4,
                due = date(col(r, "due")), dueTime = runCatching { LocalTime.parse(col(r, "time")) }.getOrNull(),
                start = date(col(r, "start")), deadline = date(col(r, "deadline")),
                evening = col(r, "evening") == "yes", someday = col(r, "someday") == "yes",
                projectId = project?.id, areaId = if (project == null) area?.id else null,
                sectionId = project?.let { p -> b.section(p, col(r, "section")) },
                tags = col(r, "tags").split(' ').filter { it.isNotBlank() },
                checklist = col(r, "checklist").lines().mapNotNull { l ->
                    val m = Regex("""^\[( |x)] (.+)$""").find(l) ?: return@mapNotNull null
                    ChecklistItem(newId(), m.groupValues[2], m.groupValues[1] == "x")
                },
                completedAt = if (status != TaskStatus.Open) parseLooseInstant(col(r, "completed")) ?: now else null,
                createdAt = parseLooseInstant(col(r, "created")) ?: Instant.EPOCH,
            ))
        }
        return b.plan(Source.NorthstarCsv)
    }

    // ---------------------------------------------------------------- text / Markdown (Things, Apple Reminders, notes)
    // One task per line, read with the Quick Add language ("Pay rent fri !p1 @home").
    // "# Heading" or "Heading:" starts a project; "## Sub" inside it starts a section;
    // "- [x]" lines come in done; indented lines under a task become its checklist; "> text" becomes notes.

    private fun planText(text: String, existing: Data, today: LocalDate, now: Instant, newId: () -> String): Plan {
        val b = Builder(existing, now, newId)
        val parser = QuickAddParser(today)
        var project: Project? = null
        var section: String? = null
        var last: Task? = null
        var headingLevel = 1
        val bullet = Regex("""^(\s*)(?:[-*•+]|\d+[.)])\s+(?:\[( |x|X)]\s+)?(.*)$""")
        val box = Regex("""^(\s*)\[( |x|X)]\s+(.*)$""")
        for (raw in text.lines()) {
            val line = raw.trimEnd()
            if (line.isBlank()) continue
            val heading = Regex("""^(#{1,6})\s+(.+)$""").find(line.trim())
            if (heading != null) {
                val level = heading.groupValues[1].length
                val name = heading.groupValues[2].trim()
                if (project != null && level > headingLevel) {
                    section = b.section(project!!, name)
                } else {
                    project = b.project(name); section = null; headingLevel = level
                }
                last = null; continue
            }
            if (!line.startsWith(" ") && !line.startsWith("\t") && line.endsWith(":") && bullet.find(line) == null) {
                project = b.project(line.dropLast(1)); section = null; headingLevel = 1; last = null; continue
            }
            if (line.trim().startsWith(">")) {
                last?.let { t -> b.tasks.replaceAll { if (it.id == t.id) it.copy(notes = (it.notes + "\n" + line.trim().removePrefix(">").trim()).trim()) else it } }
                continue
            }
            val m = bullet.find(line) ?: box.find(line)
            val indent = m?.groupValues?.get(1)?.length ?: 0
            val checked = m?.groupValues?.get(2)?.equals("x", true) == true
            val content = (m?.groupValues?.get(3) ?: line).trim()
            if (content.isEmpty()) continue
            if (indent >= 2 && last != null) {
                val parent = last!!
                b.tasks.replaceAll { if (it.id == parent.id) it.copy(checklist = it.checklist + ChecklistItem(newId(), content, checked)) else it }
                continue
            }
            val p = parser.parse(content)
            if (p.title.isBlank()) { b.skipped++; continue }
            last = b.add(Task(
                id = "", title = p.title, priority = p.priority ?: 4, due = p.due, dueTime = p.dueTime, start = p.start,
                deadline = p.deadline, evening = p.evening, someday = p.someday, recurrence = p.recurrence, tags = p.tags,
                projectId = project?.id, sectionId = section,
                status = if (checked) TaskStatus.Done else TaskStatus.Open, completedAt = if (checked) now else null,
            ))
        }
        return b.plan(Source.Text)
    }

    // ================================================================ helpers

    private fun splitLabels(content: String): Pair<String, List<String>> {
        val tags = Regex("""(?<=^|\s)@([\p{L}\p{N}_-]+)""").findAll(content).map { it.groupValues[1] }.toList()
        val title = content.replace(Regex("""(?<=^|\s)@[\p{L}\p{N}_-]+"""), "").replace(Regex("\\s+"), " ").trim()
        return title.ifEmpty { content } to tags
    }

    private fun date(s: String) = runCatching { LocalDate.parse(s.trim()) }.getOrNull()

    /** "2026-11-14", "2026-11-14T09:30:00+0000", "2026-11-14 09:30", "2026-11-14T09:30:00Z". */
    internal fun parseLooseDate(s: String): Pair<LocalDate, LocalTime?>? {
        val t = s.trim().ifEmpty { return null }
        val m = Regex("""^(\d{4}-\d{2}-\d{2})(?:[T ](\d{1,2}):(\d{2}))?""").find(t) ?: return null
        val d = runCatching { LocalDate.parse(m.groupValues[1]) }.getOrNull() ?: return null
        val time = if (m.groupValues[2].isNotEmpty()) LocalTime.of(m.groupValues[2].toInt() % 24, m.groupValues[3].toInt() % 60) else null
        // TickTick marks all-day items with 00:00.
        return d to time?.takeIf { it != LocalTime.MIDNIGHT }
    }

    private fun parseLooseInstant(s: String): Instant? {
        val t = s.trim().ifEmpty { return null }
        runCatching { return Instant.parse(t) }
        runCatching { return java.time.OffsetDateTime.parse(t, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ")).toInstant() }
        runCatching { return LocalDateTime.parse(t).atZone(ZoneId.systemDefault()).toInstant() }
        return parseLooseDate(t)?.let { (d, tm) -> d.atTime(tm ?: LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant() }
    }

    private fun csvCell(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** RFC 4180 with quoted newlines. */
    internal fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (quoted) {
                if (ch == '"') { if (text.getOrNull(i + 1) == '"') { cell.append('"'); i++ } else quoted = false } else cell.append(ch)
            } else when (ch) {
                '"' -> quoted = true
                ',' -> { row += cell.toString(); cell.clear() }
                '\r' -> Unit
                '\n' -> { row += cell.toString(); cell.clear(); rows += row; row = mutableListOf() }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString(); rows += row }
        return rows
    }

    private fun toJson(v: Any?): JsonElement = when (v) {
        null -> JsonNull
        is String -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is Number -> JsonPrimitive(v)
        is Map<*, *> -> JsonObject(v.entries.associate { it.key.toString() to toJson(it.value) })
        is Iterable<*> -> JsonArray(v.map(::toJson))
        else -> JsonPrimitive(v.toString())
    }

    private fun fromJson(e: JsonElement): Any? = when (e) {
        JsonNull -> null
        is JsonPrimitive -> if (e.isString) e.content else e.booleanOrNull ?: e.longOrNull ?: e.doubleOrNull
        is JsonObject -> e.mapValues { fromJson(it.value) }
        is JsonArray -> e.jsonArray.map(::fromJson)
    }
}
