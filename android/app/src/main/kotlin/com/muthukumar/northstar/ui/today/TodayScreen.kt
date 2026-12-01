package com.muthukumar.northstar.ui.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.NorthStarGlyph
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsCrossfade
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsProgressRing
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.components.TaskRowSkeleton
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsMotion
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.domain.todayView
import com.muthukumar.northstar.domain.upcomingView
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.ui.QuickAddDefaults
import com.muthukumar.northstar.ui.Route
import com.muthukumar.northstar.ui.common.RowContext
import com.muthukumar.northstar.ui.common.taskItems
import com.muthukumar.northstar.ui.nav
import java.time.ZoneId

@Composable
fun TodayScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val view = remember(ui, today) { todayView(ui.viewTasks, today) }
    val zone = remember { ZoneId.systemDefault() }
    val doneToday = remember(ui, today) {
        ui.snapshot.tasks.values.count { it.isDone && it.completedAt?.atZone(zone)?.toLocalDate() == today && it.id !in ui.holdingIds } + ui.holdingIds.size
    }
    val total = doneToday + view.openCount - ui.holdingIds.count { id -> view.all.any { it.id == id } }
    val tomorrowCount = remember(ui, today) { upcomingView(ui.viewTasks, today).firstOrNull()?.tasks?.size ?: 0 }

    val onCheck: (Task, Boolean) -> Unit = { t, done ->
        val change = model.setDone(t, done)
        if (done) nav.undoable(if (t.recurrence != null) "Completed · next one scheduled" else "Completed", change)
    }
    val onOpen: (Task) -> Unit = { nav.openTask(it.id) }

    // One celebration when the last task of the day is completed.
    val haptics = rememberNsHaptics()
    val glow = remember { Animatable(0f) }
    val previousOpen = remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(view.openCount, ui.snapshot.loaded) {
        if (!ui.snapshot.loaded) return@LaunchedEffect
        val before = previousOpen.value
        previousOpen.value = view.openCount
        if (before != null && before > 0 && view.openCount == 0 && doneToday > 0) {
            haptics.complete(); glow.snapTo(1f); glow.animateTo(0f, tween(NsMotion.deliberateMs))
        }
    }

    val state = rememberLazyListState()
    val reorder = com.muthukumar.northstar.ui.common.rememberReorderState(state) { _, ids -> model.reorder(ids, today = true) }
    Column(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
        NsHeader(
            title = "Today",
            subtitle = DateLabels.weekday(today.dayOfWeek) + " " + today.dayOfMonth + " " + today.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH) +
                if (total > 0) " · $doneToday of $total done" else "",
            leading = {
                NsProgressRing(if (total == 0) 0f else doneToday.toFloat() / total) {
                    NorthStarGlyph(Modifier.graphicsLayer { val s = 1f + 0.25f * glow.value; scaleX = s; scaleY = s }, size = 18.dp)
                }
            },
            actions = {
                NsIconButton(NsIcons.Search, "Search", { nav.push(Route.Search()) })
            },
        )
        NsCrossfade(
            when { !ui.snapshot.loaded -> 0; view.isEmpty -> 1; else -> 2 },
            Modifier.fillMaxSize(),
        ) { phase ->
            when (phase) {
                0 -> Column(Modifier.padding(top = 8.dp)) { repeat(5) { TaskRowSkeleton(widthFraction = listOf(0.7f, 0.5f, 0.62f, 0.4f, 0.55f)[it]) } }
                1 -> AllClear(doneToday, tomorrowCount, contentPadding, glow.value)
                else -> LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = contentPadding) {
                    view.northStar?.let { ns ->
                        header("ns", "North star")
                        taskItems(listOf(ns), ui, today, RowContext(showDate = false), onOpen, onCheck, keyPrefix = "ns", northStarId = ns.id)
                    }
                    if (view.fromEarlier.isNotEmpty()) {
                        item(key = "h-late", contentType = "header") {
                            NsSectionHeader(
                                "${view.fromEarlier.size} from earlier", Modifier.animateItem(), color = Ns.colors.danger,
                                action = "Review",
                                onAction = { nav.push(Route.Review(inbox = false)) },
                            )
                        }
                        taskItems(view.fromEarlier, ui, today, RowContext(), onOpen, onCheck, keyPrefix = "late")
                        item(key = "late-all", contentType = "add") {
                            NsButton("Move all to today", { nav.undoable("Moved ${view.fromEarlier.size} to today", model.rollover()) },
                                Modifier.animateItem().padding(horizontal = 8.dp), kind = NsButtonKind.Ghost, small = true, icon = NsIcons.ArrowRight)
                        }
                    }
                    if (view.today.isNotEmpty()) {
                        header("today", "Today")
                        taskItems(view.today, ui, today, RowContext(showDate = false), onOpen, onCheck, reorder = com.muthukumar.northstar.ui.common.ReorderSpec(reorder, "today", today = true))
                    }
                    if (view.evening.isNotEmpty()) {
                        header("evening", "This evening")
                        taskItems(view.evening, ui, today, RowContext(showDate = false), onOpen, onCheck, reorder = com.muthukumar.northstar.ui.common.ReorderSpec(reorder, "evening", today = true))
                    }
                    if (view.comingUp.isNotEmpty()) {
                        header("coming", "Coming up")
                        taskItems(view.comingUp, ui, today, RowContext(), onOpen, onCheck, keyPrefix = "coming")
                    }
                    item(key = "add", contentType = "add") {
                        Row(Modifier.animateItem().fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                            NsButton("Add to today", { nav.quickAdd(QuickAddDefaults(today = true)) }, kind = NsButtonKind.Ghost, small = true, icon = NsIcons.Plus)
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.header(key: String, text: String) {
    item(key = "h-$key", contentType = "header") { NsSectionHeader(text, Modifier.animateItem()) }
}

@Composable
private fun AllClear(done: Int, tomorrow: Int, contentPadding: PaddingValues, glow: Float) {
    val c = Ns.colors
    val nav = nav()
    Box(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 64.dp)) {
            Box(Modifier.height(56.dp), contentAlignment = Alignment.TopCenter) {
                NorthStarGlyph(Modifier.graphicsLayer { val s = 1f + 0.2f * glow; scaleX = s; scaleY = s }, size = 28.dp)
                androidx.compose.foundation.Canvas(Modifier.padding(top = 40.dp).height(12.dp).fillMaxWidth(0.4f)) {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(0f, size.height); quadraticTo(size.width / 2, 0f, size.width, size.height)
                    }
                    drawPath(path, c.lineStrong, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
            }
            androidx.compose.material3.Text(if (done > 0) "All clear for today" else "A clear day", style = Ns.type.title3, color = c.text)
            androidx.compose.material3.Text(
                (if (done > 0) "$done done. " else "Nothing planned. ") + when (tomorrow) { 0 -> "Tomorrow is open."; 1 -> "Tomorrow has 1 waiting."; else -> "Tomorrow has $tomorrow waiting." },
                style = Ns.type.callout, color = c.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NsButton("See tomorrow", { nav.push(Route.Upcoming) }, kind = NsButtonKind.Secondary, small = true)
                NsButton("Logbook", { nav.push(Route.Logbook) }, kind = NsButtonKind.Ghost, small = true)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
