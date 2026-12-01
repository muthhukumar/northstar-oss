package com.muthukumar.northstar.ui.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.ColorDot
import com.muthukumar.northstar.design.components.MetaTone
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsCrossfade
import com.muthukumar.northstar.design.components.NsEmptyState
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.components.TaskMeta
import com.muthukumar.northstar.design.components.TaskRow
import com.muthukumar.northstar.design.components.TaskRowSkeleton
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.domain.UpcomingGroup
import com.muthukumar.northstar.domain.anytimeView
import com.muthukumar.northstar.domain.daysUntil
import com.muthukumar.northstar.domain.inboxView
import com.muthukumar.northstar.domain.logbookView
import com.muthukumar.northstar.domain.somedayView
import com.muthukumar.northstar.domain.trashView
import com.muthukumar.northstar.domain.upcomingView
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.TaskStatus
import com.muthukumar.northstar.ui.AppNav
import com.muthukumar.northstar.ui.QuickAddDefaults
import com.muthukumar.northstar.ui.common.RowContext
import com.muthukumar.northstar.ui.common.of
import com.muthukumar.northstar.ui.common.taskItems
import com.muthukumar.northstar.ui.nav
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Shared scaffold for list screens: header, then skeleton → empty → list crossfade. */
@Composable
private fun ListScaffold(
    title: String,
    subtitle: String?,
    loaded: Boolean,
    empty: Boolean,
    emptyTitle: String,
    emptyBody: String,
    contentPadding: PaddingValues,
    back: Boolean,
    actions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    state: androidx.compose.foundation.lazy.LazyListState? = null,
    content: LazyListScope.() -> Unit,
) {
    val listState = state ?: androidx.compose.foundation.lazy.rememberLazyListState()
    val nav = nav()
    Column(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
        NsHeader(title, subtitle = subtitle, onBack = if (back) nav::pop else null, actions = actions)
        NsCrossfade(when { !loaded -> 0; empty -> 1; else -> 2 }, Modifier.fillMaxSize()) { phase ->
            when (phase) {
                0 -> Column(Modifier.padding(top = 8.dp)) { repeat(4) { TaskRowSkeleton(widthFraction = listOf(0.65f, 0.45f, 0.58f, 0.4f)[it]) } }
                1 -> Column(Modifier.padding(contentPadding)) { NsEmptyState(emptyTitle, emptyBody) }
                else -> LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding, content = content)
            }
        }
    }
}

private fun checkHandler(model: AppModel, nav: AppNav): (Task, Boolean) -> Unit = { t, done ->
    val change = model.setDone(t, done)
    if (done) nav.undoable("Completed", change)
}

@Composable
fun InboxScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val list = remember(ui) { inboxView(ui.viewTasks) }
    val zone = remember { ZoneId.systemDefault() }
    val onCheck = checkHandler(model, nav)
    ListScaffold(
        "Inbox", when (list.size) { 0 -> null; 1 -> "1 to process"; else -> "${list.size} to process" },
        ui.snapshot.loaded, list.isEmpty(), "Inbox zero", "New tasks without a date or project land here. Capture with +.",
        contentPadding, back = false,
        actions = if (list.isNotEmpty()) { { NsButton("Process", { nav.push(com.muthukumar.northstar.ui.Route.Review(inbox = true)) }, kind = NsButtonKind.Secondary, small = true, icon = NsIcons.Layers) } } else null,
    ) {
        items(list, key = { it.id }, contentType = { "task" }) { t ->
            val age = ChronoUnit.DAYS.between(t.createdAt.atZone(zone).toLocalDate(), today)
            val label = when { age <= 0 -> "Today"; age == 1L -> "Yesterday"; else -> "$age days" }
            TaskRow(
                t.title, t.isDone || t.id in ui.holdingIds, { onCheck(t, it) }, { nav.openTask(t.id) },
                Modifier.animateItem(fadeInSpec = Ns.motion.enter(), placementSpec = Ns.motion.gentle(), fadeOutSpec = Ns.motion.exit()).padding(horizontal = 4.dp),
                priority = t.priority,
                meta = listOf(TaskMeta(label, tone = if (age > 2) MetaTone.Accent else MetaTone.Normal)),
            )
        }
    }
}

@Composable
fun UpcomingScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val weekStart = com.muthukumar.northstar.ui.sheets.LocalWeekStart.current
    val groups = remember(ui, today, weekStart) { upcomingView(ui.viewTasks, today, weekStart) }
    val onCheck = checkHandler(model, nav)
    ListScaffold(
        "Upcoming", null, ui.snapshot.loaded, false, "", "", contentPadding, back = false,
    ) {
        groups.forEach { g ->
            val (key, label, date) = when (g) {
                is UpcomingGroup.Day -> Triple("d${g.date}", DateLabels.dayHeader(g.date, today), g.date)
                is UpcomingGroup.Week -> Triple("w${g.start}", DateLabels.weekRange(g.start), null)
                is UpcomingGroup.Month -> Triple("m${g.month}", DateLabels.monthName(g.month, today), null)
            }
            item(key = key, contentType = "header") {
                NsSectionHeader(
                    label, Modifier.animateItem(),
                    color = if (g.tasks.isEmpty()) Ns.colors.textDisabled else Ns.colors.textTertiary,
                    action = if (date != null) "Add" else null,
                    onAction = date?.let { d -> { nav.push(com.muthukumar.northstar.ui.Route.PlanDay(d)) } },
                )
            }
            taskItems(g.tasks, ui, today, RowContext(showDate = date == null), { nav.openTask(it.id) }, onCheck, keyPrefix = key)
        }
    }
}

@Composable
fun AnytimeScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val groups = remember(ui, today) { anytimeView(ui.viewTasks, ui.snapshot.areas, ui.snapshot.projects, today) }
    val onCheck = checkHandler(model, nav)
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val reorder = com.muthukumar.northstar.ui.common.rememberReorderState(state) { _, ids -> model.reorder(ids, today = false) }
    ListScaffold(
        "Anytime", "Ready whenever you are", ui.snapshot.loaded, groups.isEmpty(), "Nothing waiting",
        "Tasks without a date show up here once they're in a project or area.", contentPadding, back = true, state = state,
    ) {
        groups.forEach { g ->
            val key = "g${g.area?.id}-${g.project?.id}"
            val label = listOfNotNull(g.area?.name, g.project?.name).joinToString(" · ").ifEmpty { "No project" }
            val color = (g.project?.color ?: g.area?.color)
            item(key = key, contentType = "header") {
                NsSectionHeader(label, Modifier.animateItem(), leading = color?.let { { ColorDot(Ns.colors.of(it)) } })
            }
            taskItems(g.tasks, ui, today, RowContext(showProject = false), { nav.openTask(it.id) }, onCheck, reorder = com.muthukumar.northstar.ui.common.ReorderSpec(reorder, key))
        }
    }
}

@Composable
fun SomedayScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val list = remember(ui) { somedayView(ui.viewTasks) }
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val reorder = com.muthukumar.northstar.ui.common.rememberReorderState(state) { _, ids -> model.reorder(ids, today = false) }
    ListScaffold(
        "Someday", "Parked. Nothing here will remind you.", ui.snapshot.loaded, list.isEmpty(), "Nothing parked",
        "Move ideas here when they're not for now. They won't nag you.", contentPadding, back = true, state = state,
    ) { taskItems(list, ui, today, RowContext(), { nav.openTask(it.id) }, checkHandler(model, nav), reorder = com.muthukumar.northstar.ui.common.ReorderSpec(reorder, "someday")) }
}

@Composable
fun LogbookScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val zone = remember { ZoneId.systemDefault() }
    val days = remember(ui) { logbookView(ui.snapshot.tasks.values, zone) }
    ListScaffold(
        "Logbook", null, ui.snapshot.loaded, days.isEmpty(), "Nothing done yet",
        "Completed tasks are kept here, by day.", contentPadding, back = true,
    ) {
        days.forEach { d ->
            val label = when (daysUntil(today, d.date)) { 0L -> "Today"; -1L -> "Yesterday"; else -> DateLabels.longDate(d.date) }
            item(key = "l${d.date}", contentType = "header") { NsSectionHeader(label, Modifier.animateItem(), trailing = d.tasks.size.toString()) }
            items(d.tasks, key = { it.id }, contentType = { "task" }) { t ->
                TaskRow(
                    t.title, done = true,
                    onCheck = { if (!it) model.setDone(t, false) }, onClick = { nav.openTask(t.id) },
                    modifier = Modifier.animateItem().padding(horizontal = 4.dp),
                    meta = listOfNotNull(if (t.status == TaskStatus.Skipped) TaskMeta("Skipped") else null),
                )
            }
        }
    }
}

@Composable
fun TrashScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val nav = nav()
    val list = remember(ui) { trashView(ui.snapshot.tasks.values) }
    val now = remember { Instant.now() }
    ListScaffold(
        "Trash", "Deleted tasks are kept for 30 days", ui.snapshot.loaded, list.isEmpty(), "Trash is empty",
        "Deleted tasks wait here for 30 days, so you can restore them.", contentPadding, back = true,
        actions = if (list.isNotEmpty()) ({ NsButton("Empty", { nav.undoable("Trash emptied", model.emptyTrash()) }, kind = NsButtonKind.Destructive, small = true) }) else null,
    ) {
        items(list, key = { it.id }, contentType = { "task" }) { t ->
            val left = 30 - ChronoUnit.DAYS.between(t.trashedAt ?: now, now)
            TaskRow(
                t.title, done = false, onCheck = {}, onClick = { nav.openTask(t.id) },
                modifier = Modifier.animateItem().padding(horizontal = 4.dp),
                meta = listOf(TaskMeta("$left days left")),
                trailing = { NsIconButton(NsIcons.RotateCcw, "Restore", { nav.undoable("Restored", model.restore(t)) }) },
            )
        }
    }
}

