package com.muthukumar.northstar.domain

import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import java.time.LocalDate

/**
 * The filter query language, shared by Search, saved filters and (later) the Mac app.
 *
 *   query   := or
 *   or      := and ("OR" and)*
 *   and     := unary (["AND"] unary)*        juxtaposition means AND
 *   unary   := ("NOT" | "-") unary | "(" or ")" | atom
 *   atom    := field ":" [op] value | "#name" | "@tag" | word | "quoted phrase"
 *
 * Fields: priority/p (p1..p4, with < <= > >=), due / start / deadline (today, tomorrow, overdue,
 * none, any, 7d, -3d, 2026-12-01, with < <= > >=), is (open, done, someday, repeating, inbox, evening),
 * has (deadline, reminder, notes, date, time, subtasks), no (date, project, tags).
 * "#name" matches a project or area by name, otherwise a tag; "@tag" is always a tag.
 * Bare words search the title, notes and checklist.
 */
object FilterQuery {

    sealed interface Node
    data class And(val parts: List<Node>) : Node
    data class Or(val parts: List<Node>) : Node
    data class Not(val inner: Node) : Node
    data class Field(val field: String, val op: String, val value: String) : Node
    data class Ref(val name: String, val tagOnly: Boolean) : Node
    data class Text(val text: String) : Node
    data object All : Node

    class ParseError(message: String, val position: Int) : Exception(message)

    data class Context(
        val today: LocalDate,
        val projects: List<Project>,
        val areas: List<Area>,
        val subtaskParents: Set<String> = emptySet(),
    )

    val FIELDS = setOf("priority", "p", "due", "start", "deadline", "is", "has", "no")

    // ---------------------------------------------------------------- tokens

    private sealed interface Tok { val pos: Int }
    private data class Word(val text: String, val quoted: Boolean, override val pos: Int) : Tok
    private data class LParen(override val pos: Int) : Tok
    private data class RParen(override val pos: Int) : Tok

    private fun tokenize(s: String): List<Tok> {
        val out = mutableListOf<Tok>()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            when {
                ch.isWhitespace() -> i++
                ch == '(' -> { out += LParen(i); i++ }
                ch == ')' -> { out += RParen(i); i++ }
                ch == '"' -> {
                    val end = s.indexOf('"', i + 1)
                    if (end < 0) throw ParseError("Missing closing quote", i)
                    out += Word(s.substring(i + 1, end), true, i); i = end + 1
                }
                else -> {
                    val start = i
                    // A field value may itself be quoted: due:"..." isn't needed, but #"two words" is.
                    while (i < s.length && !s[i].isWhitespace() && s[i] != '(' && s[i] != ')') {
                        if (s[i] == '"') { val end = s.indexOf('"', i + 1); if (end < 0) throw ParseError("Missing closing quote", i); i = end + 1 }
                        else i++
                    }
                    out += Word(s.substring(start, i), false, start)
                }
            }
        }
        return out
    }

    // ---------------------------------------------------------------- parser

    fun parse(query: String): Node {
        val toks = tokenize(query)
        if (toks.isEmpty()) return All
        var p = 0
        fun peek() = toks.getOrNull(p)
        fun isKw(t: Tok?, kw: String) = t is Word && !t.quoted && t.text.equals(kw, ignoreCase = false) && t.text == kw

        lateinit var orExpr: () -> Node
        fun unary(): Node {
            val t = peek() ?: throw ParseError("Expected a condition", query.length)
            return when {
                isKw(t, "NOT") -> { p++; Not(unary()) }
                t is Word && !t.quoted && t.text.startsWith("-") && t.text.length > 1 -> {
                    p++; Not(atom(Word(t.text.substring(1), false, t.pos + 1)))
                }
                t is LParen -> {
                    p++
                    val inner = orExpr()
                    if (peek() !is RParen) throw ParseError("Missing )", peek()?.pos ?: query.length)
                    p++; inner
                }
                t is RParen -> throw ParseError("Unexpected )", t.pos)
                t is Word && !t.quoted && (t.text == "AND" || t.text == "OR") -> throw ParseError("${t.text} needs a condition before it", t.pos)
                else -> { p++; atom(t as Word) }
            }
        }
        fun andExpr(): Node {
            val parts = mutableListOf(unary())
            while (true) {
                val t = peek() ?: break
                if (t is RParen || isKw(t, "OR")) break
                if (isKw(t, "AND")) { p++; if (peek() == null) throw ParseError("AND needs a condition after it", t.pos) }
                parts += unary()
            }
            return if (parts.size == 1) parts[0] else And(parts)
        }
        orExpr = {
            val parts = mutableListOf(andExpr())
            while (isKw(peek(), "OR")) {
                val at = peek()!!.pos
                p++
                if (peek() == null) throw ParseError("OR needs a condition after it", at)
                parts += andExpr()
            }
            if (parts.size == 1) parts[0] else Or(parts)
        }
        val node = orExpr()
        peek()?.let { throw ParseError(if (it is RParen) "Unexpected )" else "Unexpected text", it.pos) }
        return node
    }

    private val OPS = listOf("<=", ">=", "<", ">", "=")

    private fun atom(w: Word): Node {
        val t = w.text
        if (w.quoted) return Text(t)
        if (t.startsWith("#") && t.length > 1) return Ref(t.substring(1).trim('"'), tagOnly = false)
        if (t.startsWith("@") && t.length > 1) return Ref(t.substring(1).trim('"'), tagOnly = true)
        val colon = t.indexOf(':')
        if (colon > 0) {
            val field = t.substring(0, colon).lowercase()
            if (field in FIELDS) {
                var rest = t.substring(colon + 1)
                val op = OPS.firstOrNull { rest.startsWith(it) } ?: "="
                if (rest.startsWith(op)) rest = rest.substring(op.length)
                if (rest.isEmpty()) throw ParseError("$field: needs a value", w.pos + colon + 1)
                val f = if (field == "p") "priority" else field
                validate(f, op, rest.lowercase(), w.pos)
                return Field(f, op, rest.lowercase())
            }
        }
        return Text(t)
    }

    private val IS = setOf("open", "done", "someday", "repeating", "inbox", "evening", "trashed")
    private val HAS = setOf("deadline", "reminder", "notes", "date", "time", "subtasks", "start", "checklist")
    private val NO = setOf("date", "project", "tags", "deadline")

    private fun validate(field: String, op: String, v: String, pos: Int) {
        when (field) {
            "priority" -> if (priorityOf(v) == null) throw ParseError("Priority is p1 to p4", pos)
            "due", "start", "deadline" -> if (v !in setOf("none", "any", "overdue") && dateOf(v, LocalDate.of(2000, 1, 1)) == null)
                throw ParseError("Use today, tomorrow, overdue, none, 7d or a date like 2026-12-01", pos)
            "is" -> if (v !in IS || op != "=") throw ParseError("is: takes ${IS.joinToString(", ")}", pos)
            "has" -> if (v !in HAS || op != "=") throw ParseError("has: takes ${HAS.joinToString(", ")}", pos)
            "no" -> if (v !in NO || op != "=") throw ParseError("no: takes ${NO.joinToString(", ")}", pos)
        }
    }

    private fun priorityOf(v: String): Int? = v.removePrefix("p").toIntOrNull()?.takeIf { it in 1..4 }

    private fun dateOf(v: String, today: LocalDate): LocalDate? = when {
        v == "today" -> today
        v == "tomorrow" -> today.plusDays(1)
        v == "yesterday" -> today.minusDays(1)
        Regex("^-?\\d+d$").matches(v) -> today.plusDays(v.dropLast(1).toLong())
        Regex("^-?\\d+w$").matches(v) -> today.plusWeeks(v.dropLast(1).toLong())
        else -> runCatching { LocalDate.parse(v) }.getOrNull()
    }

    // ---------------------------------------------------------------- evaluation

    fun matches(node: Node, t: Task, ctx: Context): Boolean = when (node) {
        All -> true
        is And -> node.parts.all { matches(it, t, ctx) }
        is Or -> node.parts.any { matches(it, t, ctx) }
        is Not -> !matches(node.inner, t, ctx)
        is Text -> node.text.isBlank() || listOf(t.title, t.notes).any { it.contains(node.text, ignoreCase = true) } ||
            t.checklist.any { it.text.contains(node.text, ignoreCase = true) }
        is Ref -> refMatches(node, t, ctx)
        is Field -> fieldMatches(node, t, ctx)
    }

    private fun refMatches(r: Ref, t: Task, ctx: Context): Boolean {
        val name = r.name.replace('-', ' ')
        fun same(a: String) = a.equals(r.name, true) || a.equals(name, true) || a.replace(' ', '-').equals(r.name, true)
        if (!r.tagOnly) {
            val project = ctx.projects.firstOrNull { same(it.name) }
            val area = ctx.areas.firstOrNull { same(it.name) }
            if (project != null || area != null) {
                return (project != null && t.projectId == project.id) ||
                    (area != null && (t.areaId == area.id || ctx.projects.any { it.id == t.projectId && it.areaId == area.id }))
            }
        }
        return t.tags.any { same(it) }
    }

    private fun fieldMatches(f: Field, t: Task, ctx: Context): Boolean = when (f.field) {
        "priority" -> {
            val want = priorityOf(f.value)!!
            // "Higher" priority is a smaller number: priority:>=p2 means p1 or p2.
            when (f.op) { "=" -> t.priority == want; "<" -> t.priority > want; "<=" -> t.priority >= want; ">" -> t.priority < want; else -> t.priority <= want }
        }
        "due", "start", "deadline" -> {
            val d = when (f.field) { "due" -> t.due; "start" -> t.start; else -> t.deadline }
            when (f.value) {
                "none" -> d == null
                "any" -> d != null
                "overdue" -> d != null && d.isBefore(ctx.today) && t.status == TaskStatus.Open
                else -> {
                    val target = dateOf(f.value, ctx.today)!!
                    if (d == null) false else when (f.op) {
                        "<" -> d.isBefore(target)
                        "<=" -> !d.isAfter(target)
                        ">" -> d.isAfter(target)
                        ">=" -> !d.isBefore(target)
                        else -> d == target
                    }
                }
            }
        }
        "is" -> when (f.value) {
            "open" -> t.status == TaskStatus.Open
            "done" -> t.status == TaskStatus.Done
            "trashed" -> t.status == TaskStatus.Trashed
            "someday" -> t.someday
            "repeating" -> t.recurrence != null
            "inbox" -> t.isInbox
            "evening" -> t.evening
            else -> false
        }
        "has" -> when (f.value) {
            "deadline" -> t.deadline != null
            "reminder" -> t.reminders.isNotEmpty()
            "notes" -> t.notes.isNotBlank()
            "date" -> t.due != null
            "time" -> t.dueTime != null
            "start" -> t.start != null
            "checklist" -> t.checklist.isNotEmpty()
            "subtasks" -> t.id in ctx.subtaskParents
            else -> false
        }
        "no" -> when (f.value) {
            "date" -> t.due == null && !t.someday
            "project" -> t.projectId == null && t.areaId == null
            "tags" -> t.tags.isEmpty()
            "deadline" -> t.deadline == null
            else -> false
        }
        else -> false
    }

    /** Does the query mention completion state? If not, filters show open tasks only. */
    fun mentionsStatus(node: Node): Boolean = when (node) {
        is And -> node.parts.any(::mentionsStatus)
        is Or -> node.parts.any(::mentionsStatus)
        is Not -> mentionsStatus(node.inner)
        is Field -> node.field == "is" && node.value in setOf("open", "done", "trashed")
        else -> false
    }

    /**
     * Run a query over all tasks. Trashed tasks only show for is:trashed; unless the query says
     * otherwise, only open tasks match (completed ones need is:done).
     */
    fun run(query: String, tasks: Collection<Task>, ctx: Context): Result<List<Task>> = runCatching {
        val node = parse(query)
        val status = mentionsStatus(node)
        tasks.filter { t ->
            (status || t.status == TaskStatus.Open) && (t.status != TaskStatus.Trashed || status) && matches(node, t, ctx)
        }.sortedWith(compareBy<Task>({ it.status != TaskStatus.Open }, { it.due ?: LocalDate.MAX }, { it.priority }, { it.order }))
    }

    // ---------------------------------------------------------------- builder model

    /** A flat condition for the builder: field · operator · value, plus a negation flag. */
    data class Condition(val field: String, val op: String = "=", val value: String, val negate: Boolean = false) {
        fun toText(): String {
            val atom = when (field) {
                "project" -> "#" + quoteIfNeeded(value)
                "tag" -> "@" + quoteIfNeeded(value)
                "text" -> if (value.any { it.isWhitespace() }) "\"$value\"" else value
                else -> "$field:" + (if (op == "=") "" else op) + value
            }
            return if (negate) "-$atom" else atom
        }
    }

    data class Builder(val any: Boolean, val conditions: List<Condition>) {
        fun toText(): String = conditions.joinToString(if (any) " OR " else " AND ") { it.toText() }
    }

    private fun quoteIfNeeded(s: String) = if (s.any { it.isWhitespace() }) "\"$s\"" else s

    /** The builder can show a query when it is one flat AND or OR of simple conditions; null otherwise. */
    fun toBuilder(query: String): Builder? {
        val node = runCatching { parse(query) }.getOrNull() ?: return null
        fun cond(n: Node): Condition? = when (n) {
            is Field -> Condition(n.field, n.op, n.value)
            is Ref -> Condition(if (n.tagOnly) "tag" else "project", value = n.name)
            is Text -> Condition("text", value = n.text)
            is Not -> cond(n.inner)?.takeIf { !it.negate }?.copy(negate = true)
            else -> null
        }
        return when (node) {
            All -> Builder(false, emptyList())
            is And -> node.parts.map { cond(it) ?: return null }.let { Builder(false, it) }
            is Or -> node.parts.map { cond(it) ?: return null }.let { Builder(true, it) }
            else -> cond(node)?.let { Builder(false, listOf(it)) }
        }
    }
}
