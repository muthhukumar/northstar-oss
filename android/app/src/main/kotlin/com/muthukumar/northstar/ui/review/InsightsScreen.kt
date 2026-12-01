package com.muthukumar.northstar.ui.review

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.NorthStarGlyph
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.domain.Insights
import com.muthukumar.northstar.domain.somedayView
import com.muthukumar.northstar.domain.inboxView
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.TaskStatus
import com.muthukumar.northstar.ui.Route
import com.muthukumar.northstar.ui.common.RowContext
import com.muthukumar.northstar.ui.common.taskItems
import com.muthukumar.northstar.ui.nav
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

// ---------------------------------------------------------------- G1 Insights

@Composable
fun InsightsScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val nav = nav()
    val c = Ns.colors
    val zone = remember { ZoneId.systemDefault() }
    val s = remember(ui, today, settings) {
        Insights.summarize(ui.snapshot.tasks.values, ui.snapshot.areas, ui.snapshot.projects, today, zone, settings?.restDays.orEmpty())
    }
    Column(Modifier.fillMaxSize().background(c.canvas)) {
        NsHeader("Insights", subtitle = "The last 12 weeks", onBack = nav::pop)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding)) {
            Constellation(s.sky, today, Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val avg = s.fourWeekAverage
                StatTile("This week", s.thisWeek.toString(),
                    when { avg == 0.0 -> "First weeks"; s.thisWeek >= avg -> "Above your ${fmt(avg)} average"; else -> "So far · average ${fmt(avg)}" },
                    Modifier.weight(1f))
                StatTile("Streak", s.streak.toString(),
                    when { s.streak == 0 -> "Paused. Starts again with one task"; s.streakWaiting -> "One task today keeps it going"; else -> if (s.streak == 1) "day" else "days in a row" },
                    Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Longest streak", s.longestStreak.toString(), "in these 12 weeks", Modifier.weight(1f))
                StatTile("Done", s.total12Weeks.toString(), "in 12 weeks", Modifier.weight(1f))
            }
            NsSectionHeader("When you finish things", trailing = "last 4 weeks")
            Bars(s.partsOfDay, Modifier.padding(horizontal = 16.dp))
            if (s.areas.isNotEmpty()) {
                NsSectionHeader("Where your effort went", trailing = "last 4 weeks")
                Bars(s.areas, Modifier.padding(horizontal = 16.dp))
            }
            Spacer(Modifier.height(16.dp))
            NsButton("Start weekly review", { nav.push(Route.WeeklyReview) }, Modifier.padding(horizontal = 16.dp), kind = NsButtonKind.Secondary, icon = NsIcons.History)
        }
    }
}

private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.roundToInt().toString() else "%.1f".format(d)

@Composable
private fun StatTile(label: String, value: String, note: String, modifier: Modifier = Modifier) {
    val c = Ns.colors
    val motion = Ns.motion
    val shape = RoundedCornerShape(NsRadius.radiusMd)
    Column(modifier.clip(shape).background(c.surface).border(1.dp, c.lineSubtle, shape).padding(14.dp)) {
        Text(label, style = Ns.type.caption, color = c.textSecondary)
        AnimatedContent(value, label = "stat", transitionSpec = { fadeIn(motion.enter()) togetherWith fadeOut(motion.exit()) }) { v ->
            Text(v, style = Ns.type.numeral.copy(fontSize = Ns.type.title1.fontSize, lineHeight = Ns.type.title1.lineHeight), color = c.text)
        }
        Text(note, style = Ns.type.footnote, color = c.textTertiary)
    }
}

/**
 * The 12 weeks as a night sky: one dot per day (columns = weeks, rows = Mon..Sun). Brighter and
 * bigger = more done; days with nothing are dark sky, never red. Consecutive active days are joined
 * by faint lines, like a constellation. Tap a day to read it. Dots fade in once, left to right.
 */
@Composable
fun Constellation(sky: List<List<Int?>>, today: LocalDate, modifier: Modifier = Modifier) {
    val c = Ns.colors
    val motion = Ns.motion
    val haptics = rememberNsHaptics()
    val max = (sky.flatten().filterNotNull().maxOrNull() ?: 0).coerceAtLeast(1)
    val reveal = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(900)) }
    var picked by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val weeks = sky.size
    val firstMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((weeks - 1).toLong())
    val shape = RoundedCornerShape(NsRadius.radiusLg)
    Column(modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.lineSubtle, shape).padding(14.dp)) {
        val label = picked?.let { (w, d) ->
            val day = firstMonday.plusWeeks(w.toLong()).plusDays(d.toLong())
            val n = sky[w][d] ?: 0
            DateLabels.weekday(day.dayOfWeek) + " " + day.dayOfMonth + " " + day.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH) +
                " · " + if (n == 0) "rest" else "$n done"
        } ?: "Tap a star"
        AnimatedContent(label, label = "skyLabel", transitionSpec = { fadeIn(motion.enter()) togetherWith fadeOut(motion.exit()) }) {
            Text(it, style = Ns.type.footnote, color = c.textSecondary)
        }
        Spacer(Modifier.height(10.dp))
        val dim = c.lineStrong
        val accent = c.accent
        val line = c.accent.copy(alpha = 0.22f)
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(weeks / 7f)
                .semantics { contentDescription = "Completions over the last 12 weeks, ${sky.flatten().sumOf { it ?: 0 }} in total" }
                .pointerInput(sky) {
                    detectTapGestures { p ->
                        val cw = size.width / weeks.toFloat(); val ch = size.height / 7f
                        val w = (p.x / cw).toInt().coerceIn(0, weeks - 1); val d = (p.y / ch).toInt().coerceIn(0, 6)
                        if (sky[w][d] != null) { haptics.tick(); picked = w to d }
                    }
                },
        ) {
            val cw = size.width / weeks; val ch = size.height / 7f
            fun center(w: Int, d: Int) = Offset(cw * (w + 0.5f), ch * (d + 0.5f))
            val r = minOf(cw, ch) * 0.36f
            // The figure: one line through each week's brightest day, week to week.
            var prev: Offset? = null
            for (w in 0 until weeks) {
                if (reveal.value * weeks <= w) break
                val best = (0 until 7).filter { (sky[w][it] ?: 0) > 0 }.maxByOrNull { sky[w][it]!! }
                if (best == null) { prev = null; continue }
                val o = center(w, best)
                prev?.let { drawLine(line, it, o, strokeWidth = 1.2.dp.toPx()) }
                prev = o
            }
            for (w in 0 until weeks) for (d in 0 until 7) {
                val n = sky[w][d] ?: continue
                val appear = (reveal.value * weeks - w).coerceIn(0f, 1f)
                if (appear <= 0f) continue
                val o = center(w, d)
                if (n == 0) drawCircle(dim.copy(alpha = 0.35f * appear), radius = r * 0.22f, center = o)
                else {
                    val k = n.toFloat() / max
                    drawCircle(accent.copy(alpha = (0.35f + 0.65f * k) * appear), radius = r * (0.4f + 0.6f * k) * appear, center = o)
                }
                if (picked == w to d) drawCircle(c.text, radius = r * 1.15f, center = o, style = Stroke(1.5.dp.toPx()))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("12 weeks ago", style = Ns.type.caption, color = c.textTertiary, modifier = Modifier.weight(1f))
            Text("This week", style = Ns.type.caption, color = c.textTertiary)
        }
    }
}

/** Horizontal bars, one series: labels and values in text colours, the bar carries no meaning beyond length. */
@Composable
private fun Bars(rows: List<Pair<String, Int>>, modifier: Modifier = Modifier) {
    val c = Ns.colors
    val max = (rows.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { (label, n) ->
            val target = n.toFloat() / max
            var shown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { shown = true }
            val frac by animateFloatAsState(if (shown) target else 0f, Ns.motion.gentle(), label = "bar")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = Ns.type.callout, color = c.text, modifier = Modifier.width(96.dp))
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(c.lineSubtle)) {
                    Box(Modifier.fillMaxWidth(frac.coerceAtLeast(if (n > 0) 0.02f else 0f)).height(10.dp).clip(RoundedCornerShape(4.dp)).background(c.accent))
                }
                Text(n.toString(), style = Ns.type.callout, color = c.textSecondary, modifier = Modifier.width(40.dp).padding(start = 10.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- G2 Weekly review

private val STEPS = listOf("Celebrate", "Inbox", "Stale projects", "Someday", "Next week")

@Composable
fun WeeklyReviewScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    val zone = remember { ZoneId.systemDefault() }
    var step by remember { mutableIntStateOf(0) }
    var forward by remember { mutableStateOf(true) }
    var kept by remember { mutableStateOf(setOf<String>()) }
    val motion = Ns.motion
    Column(Modifier.fillMaxSize().background(c.canvas)) {
        NsHeader("Weekly review", subtitle = "${step + 1} of ${STEPS.size} · ${STEPS[step]}", onBack = nav::pop)
        StepDots(step, Modifier.padding(horizontal = 16.dp))
        AnimatedContent(step, Modifier.weight(1f), label = "step", transitionSpec = {
            val dir = if (forward) 1 else -1
            (slideInHorizontally(motion.gentle()) { it / 3 * dir } + fadeIn(motion.enter())) togetherWith (slideOutHorizontally(motion.gentle()) { -it / 3 * dir } + fadeOut(motion.exit()))
        }) { s ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp)) {
                when (s) {
                    0 -> {
                        val sum = Insights.summarize(ui.snapshot.tasks.values, ui.snapshot.areas, ui.snapshot.projects, today, zone)
                        item(key = "c1") {
                            Column(Modifier.padding(horizontal = 16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NorthStarGlyph(size = 28.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text(sum.thisWeek.toString(), style = Ns.type.numeral, color = c.text)
                                }
                                Text(if (sum.thisWeek == 1) "task done this week." else "tasks done this week.", style = Ns.type.title3, color = c.text)
                                Text(if (sum.fourWeekAverage > 0) "Your recent average is ${fmt(sum.fourWeekAverage)} a week." else "Every one counts.",
                                    style = Ns.type.callout, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                                Constellation(sum.sky, today)
                            }
                        }
                    }
                    1 -> {
                        val inbox = inboxView(ui.viewTasks)
                        item(key = "i1") {
                            Column(Modifier.padding(horizontal = 16.dp)) {
                                Text(if (inbox.isEmpty()) "Inbox zero." else "${inbox.size} in the Inbox", style = Ns.type.title2, color = c.text)
                                Text(if (inbox.isEmpty()) "Nothing waiting to be sorted." else "Give each one a home: a day, a project, or Someday.",
                                    style = Ns.type.callout, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                                if (inbox.isNotEmpty()) NsButton("Process one by one", { nav.push(Route.Review(inbox = true)) }, icon = NsIcons.Layers)
                            }
                        }
                    }
                    2 -> {
                        val stale = Insights.staleProjects(ui.snapshot.tasks.values, ui.snapshot.projects, today, zone).filter { it.id !in kept }
                        item(key = "p1") {
                            Column(Modifier.padding(horizontal = 16.dp)) {
                                Text(if (stale.isEmpty()) "Every project is moving." else "Quiet for two weeks", style = Ns.type.title2, color = c.text)
                                Text(if (stale.isEmpty()) "No project has gone two weeks without activity." else "Keep it, park it, or call it done.",
                                    style = Ns.type.callout, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                            }
                        }
                        stale.forEach { p -> item(key = "sp-" + p.id) { StaleProject(model, p, Modifier.animateItem(), onKeep = { kept = kept + p.id }) } }
                    }
                    3 -> {
                        val someday = somedayView(ui.viewTasks)
                        item(key = "s1") {
                            Column(Modifier.padding(horizontal = 16.dp)) {
                                Text("Someday", style = Ns.type.title2, color = c.text)
                                Text(if (someday.isEmpty()) "Nothing parked." else "Anything ready to come back? Swipe left to give it a date.",
                                    style = Ns.type.callout, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                            }
                        }
                        taskItems(someday, ui, today, RowContext(), { nav.openTask(it.id) }, { t, d -> model.setDone(t, d) }, keyPrefix = "wr-s")
                    }
                    else -> {
                        val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                        item(key = "n1") {
                            Column(Modifier.padding(horizontal = 16.dp)) {
                                Text("Next week", style = Ns.type.title2, color = c.text)
                                Text("A look ahead, so Monday holds no surprises.", style = Ns.type.callout, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                            }
                        }
                        (0 until 7).forEach { i ->
                            val day = monday.plusDays(i.toLong())
                            val tasks = ui.viewTasks.filter { it.status == TaskStatus.Open && (it.due == day || it.deadline == day) }
                            item(key = "d$i") {
                                com.muthukumar.northstar.design.components.NsListRow(
                                    DateLabels.weekday(day.dayOfWeek, long = true) + " " + day.dayOfMonth,
                                    value = when (tasks.size) { 0 -> "Free"; 1 -> tasks[0].title.take(28); else -> "${tasks.size} tasks" },
                                    chevron = false,
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(contentPadding).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) NsButton("Back", { forward = false; step-- }, kind = NsButtonKind.Ghost, icon = NsIcons.ChevronLeft)
            Spacer(Modifier.weight(1f))
            if (step < STEPS.lastIndex) NsButton("Next", { haptics.tick(); forward = true; step++ })
            else NsButton("Finish", { haptics.complete(); nav.pop() }, icon = NsIcons.Check)
        }
    }
}

@Composable
private fun StepDots(step: Int, modifier: Modifier = Modifier) {
    val c = Ns.colors
    Row(modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        STEPS.indices.forEach { i ->
            val w by animateFloatAsState(if (i == step) 22f else 8f, Ns.motion.bouncy(), label = "dot")
            Box(Modifier.height(8.dp).width(w.dp).clip(CircleShape).background(if (i <= step) c.accent else c.line))
        }
    }
}

@Composable
private fun StaleProject(model: AppModel, p: Project, modifier: Modifier, onKeep: () -> Unit) {
    val c = Ns.colors
    val nav = nav()
    val shape = RoundedCornerShape(NsRadius.radiusMd)
    Column(modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.lineSubtle, shape).padding(14.dp)) {
        Text(p.name, style = Ns.type.bodyStrong, color = c.text)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NsButton("Keep", onKeep, kind = NsButtonKind.Secondary, small = true)
            NsButton("Someday", {
                val ui = model.ui.value
                val open = ui.snapshot.tasks.values.filter { it.projectId == p.id && it.isOpen }
                nav.undoable("Parked ${p.name} in Someday", model.bulkEdit(open, "Moved to Someday") { it.copy(someday = true, due = null) })
            }, kind = NsButtonKind.Secondary, small = true, icon = NsIcons.Archive)
            NsButton("Complete", { nav.undoable("${p.name} completed", model.completeProject(p)) }, kind = NsButtonKind.Secondary, small = true, icon = NsIcons.CircleCheck)
        }
    }
}
