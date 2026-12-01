package com.muthukumar.northstar.ui.lists

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.ColorDot
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsEmptyState
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsIcon
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.domain.anytimeView
import com.muthukumar.northstar.domain.inboxView
import com.muthukumar.northstar.domain.somedayView
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.ui.QuickAddDefaults
import com.muthukumar.northstar.ui.common.of
import com.muthukumar.northstar.ui.nav
import java.time.LocalDate

/**
 * Plan a day (from Upcoming's "Add" on a day): every task without a date, grouped like Anytime (with the
 * Inbox first and Someday last). Tap tasks to select them, then schedule them all on [date] in one go
 * (one Undo). "New task" is still in the header for something that isn't written down yet.
 */
@Composable
fun PlanDayScreen(model: AppModel, date: LocalDate, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val c = Ns.colors
    var picked by rememberSaveable { mutableStateOf(listOf<String>()) }
    val groups = remember(ui, today) {
        buildList {
            inboxView(ui.viewTasks).takeIf { it.isNotEmpty() }?.let { add(Triple("Inbox", null as com.muthukumar.northstar.model.ProjectColor?, it)) }
            anytimeView(ui.viewTasks, ui.snapshot.areas, ui.snapshot.projects, today).forEach { g ->
                add(Triple(listOfNotNull(g.area?.name, g.project?.name).joinToString(" · ").ifEmpty { "No project" }, g.project?.color ?: g.area?.color, g.tasks))
            }
            somedayView(ui.viewTasks).takeIf { it.isNotEmpty() }?.let { add(Triple("Someday", null, it)) }
        }
    }
    val dayLabel = DateLabels.relative(date, today)
    Box(Modifier.fillMaxSize().background(c.canvas)) {
        Column(Modifier.fillMaxSize()) {
            NsHeader(
                "Plan $dayLabel", subtitle = "Pick tasks for ${DateLabels.longDate(date)}", onBack = nav::pop,
                actions = { NsIconButton(NsIcons.Plus, "New task on $dayLabel", { nav.quickAdd(QuickAddDefaults(due = date)) }) },
            )
            if (groups.isEmpty()) {
                Column(Modifier.padding(contentPadding)) { NsEmptyState("Nothing unscheduled", "Every task already has a date. Add a new one with +.") }
            } else LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + if (picked.isNotEmpty()) 72.dp else 0.dp),
            ) {
                groups.forEach { (label, color, tasks) ->
                    item(key = "h-$label", contentType = "header") {
                        NsSectionHeader(label, Modifier.animateItem(), leading = color?.let { { ColorDot(c.of(it)) } }, trailing = tasks.size.toString())
                    }
                    items(tasks, key = { "t-" + it.id }, contentType = { "task" }) { t ->
                        PickRow(t, t.id in picked, Modifier.animateItem()) { on -> picked = if (on) picked + t.id else picked - t.id }
                    }
                }
            }
        }
        AnimatedVisibility(
            picked.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding()),
            enter = fadeIn(Ns.motion.fast()) + slideInVertically(Ns.motion.snappy()) { it },
            exit = fadeOut(Ns.motion.fast()) + slideOutVertically(Ns.motion.fast()) { it },
        ) {
            var last by remember { mutableStateOf(0) }
            if (picked.isNotEmpty()) last = picked.size
            NsButton(
                "Schedule $last for $dayLabel",
                onClick = {
                    val tasks = picked.mapNotNull { ui.snapshot.tasks[it] }
                    val ch = model.bulkEdit(tasks, "Date changed") { it.copy(due = date, someday = false, evening = false) }
                    nav.pop()
                    nav.undoable(if (tasks.size == 1) "Scheduled $dayLabel" else "${tasks.size} scheduled $dayLabel", ch)
                },
                icon = NsIcons.CalendarDays,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PickRow(t: Task, on: Boolean, modifier: Modifier, onToggle: (Boolean) -> Unit) {
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    val bg by animateColorAsState(if (on) c.accentSoft else Color.Transparent, Ns.motion.fast(), label = "pickBg")
    val ring by animateColorAsState(if (on) c.accent else c.lineStrong, Ns.motion.fast(), label = "pickRing")
    val tick by animateFloatAsState(if (on) 1f else 0f, Ns.motion.bouncy(), label = "pickTick")
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.dp).heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp)).background(bg)
            .toggleable(on, role = Role.Checkbox) { haptics.tick(); onToggle(it) }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(22.dp).graphicsLayer { scaleX = tick; scaleY = tick; alpha = tick }.clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                NsIcon(NsIcons.Check, tint = c.onAccent, size = 14.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(t.title, style = Ns.type.body, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val dl = t.deadline
            if (dl != null) Text("Deadline " + DateLabels.relative(dl, LocalDate.now()), style = Ns.type.caption, color = c.textTertiary)
        }
        if (t.priority in 1..2) NsIcon(NsIcons.Flag, tint = if (t.priority == 1) c.accentInk else c.priority2, size = 14.dp)
    }
}
