package com.muthukumar.northstar.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.ColorDot
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsIcon
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.components.NsListRow
import com.muthukumar.northstar.design.components.NsProgressRing
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.tokens.NsRadius
import com.muthukumar.northstar.domain.anytimeView
import com.muthukumar.northstar.domain.projectProgress
import com.muthukumar.northstar.domain.somedayView
import com.muthukumar.northstar.domain.trashView
import com.muthukumar.northstar.model.TaskStatus
import com.muthukumar.northstar.ui.Route
import com.muthukumar.northstar.ui.common.of
import com.muthukumar.northstar.ui.nav

@Composable
fun BrowseScreen(model: AppModel, contentPadding: PaddingValues) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val nav = nav()
    val s = ui.snapshot
    val counts = remember(ui, today) {
        listOf(
            anytimeView(ui.viewTasks, s.areas, s.projects, today).sumOf { it.tasks.size },
            somedayView(ui.viewTasks).size,
            trashView(s.tasks.values).size,
        )
    }
    val progress = remember(ui) { com.muthukumar.northstar.domain.allProjectProgress(s.tasks.values) }
    val tags = remember(ui) { s.tasks.values.filter { it.status == TaskStatus.Open }.flatMap { it.tags }.groupingBy { it }.eachCount().toSortedMap() }
    var create by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
        NsHeader("Browse", actions = {
            NsIconButton(NsIcons.Plus, "New project or area", { create = 1 })
            NsIconButton(NsIcons.Settings, "Settings", { nav.push(Route.Settings) })
        })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            item(key = "search") { SearchField { nav.push(Route.Search()) } }
            item(key = "views") {
                Column {
                    NsListRow("Anytime", icon = NsIcons.Layers, value = counts[0].takeIf { it > 0 }?.toString(), onClick = { nav.push(Route.Anytime) })
                    NsListRow("Someday", icon = NsIcons.Archive, value = counts[1].takeIf { it > 0 }?.toString(), onClick = { nav.push(Route.Someday) })
                    NsListRow("Logbook", icon = NsIcons.BookCheck, onClick = { nav.push(Route.Logbook) })
                    NsListRow("Trash", icon = NsIcons.Trash2, value = counts[2].takeIf { it > 0 }?.toString(), onClick = { nav.push(Route.Trash) })
                    NsListRow("Insights", icon = NsIcons.Sparkles, onClick = { nav.push(Route.Insights) })
                    NsListRow("Weekly review", icon = NsIcons.History, onClick = { nav.push(Route.WeeklyReview) })
                }
            }
            s.areas.forEach { area ->
                item(key = "a-${area.id}") {
                    NsSectionHeader(area.name, Modifier.animateItem().clickable { nav.push(Route.Area(area.id)) }, leading = { ColorDot(Ns.colors.of(area.color)) })
                }
                items(s.projects.filter { it.areaId == area.id && !it.completed }, key = { "p-" + it.id }) { p ->
                    val (done, total) = progress[p.id] ?: (0 to 0)
                    NsListRow(
                        p.name, Modifier.animateItem(),
                        leading = { NsProgressRing(if (total == 0) 0f else done.toFloat() / total, size = 20.dp, stroke = 2.dp) },
                        value = if (total > 0) "$done/$total" else null,
                        onClick = { nav.push(Route.Project(p.id)) },
                    )
                }
            }
            val loose = s.projects.filter { it.areaId == null && !it.completed }
            if (loose.isNotEmpty()) {
                item(key = "h-projects") { NsSectionHeader("Projects") }
                items(loose, key = { "p-" + it.id }) { p ->
                    NsListRow(p.name, Modifier.animateItem(), leading = { ColorDot(Ns.colors.of(p.color)) }, onClick = { nav.push(Route.Project(p.id)) })
                }
            }
            if (tags.isNotEmpty()) {
                item(key = "h-tags") { NsSectionHeader("Tags") }
                items(tags.entries.toList(), key = { "t-" + it.key }) { (tag, n) ->
                    NsListRow("#$tag", Modifier.animateItem(), icon = NsIcons.Hash, value = n.toString(), onClick = { nav.push(Route.Tag(tag)) })
                }
            }
            item(key = "h-filters") { NsSectionHeader("Saved filters", action = "New", onAction = { nav.push(Route.FilterEdit()) }) }
            if (s.filters.isEmpty()) item(key = "f-empty") {
                Text("Save a search to come back to it. Try p:p1 due:<=7d.", style = Ns.type.footnote, color = Ns.colors.textTertiary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            run {
                items(s.filters, key = { "f-" + it.id }) { f ->
                    NsListRow(f.name, Modifier.animateItem(), icon = NsIcons.ListFilter, onClick = { nav.push(Route.Filter(f.id)) })
                }
            }
        }
    }
    when (create) {
        1 -> com.muthukumar.northstar.ui.project.OptionsSheet({ if (create == 1) create = 0 }) { close ->
            com.muthukumar.northstar.design.components.NsSheetOption("New project", { close { create = 2 } }, icon = NsIcons.Folder)
            com.muthukumar.northstar.design.components.NsSheetOption("New area", { close { create = 3 } }, icon = NsIcons.Layers)
        }
        2 -> com.muthukumar.northstar.ui.organise.ProjectEditorSheet(null, s.areas, null, today, model::newId, { create = 0 }) { p ->
            model.saveProject(p); nav.push(Route.Project(p.id))
        }
        3 -> com.muthukumar.northstar.ui.organise.AreaEditorSheet(null, model::newId, { create = 0 }) { a -> model.saveArea(a) }
    }
}

@Composable
private fun SearchField(onClick: () -> Unit) {
    val c = Ns.colors
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().height(44.dp)
            .clip(RoundedCornerShape(NsRadius.radiusSm)).background(c.surface).border(1.dp, c.line, RoundedCornerShape(NsRadius.radiusSm))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NsIcon(NsIcons.Search, tint = c.textTertiary, size = 18.dp)
        Text("Search tasks, projects, tags", style = Ns.type.body, color = c.textTertiary)
    }
}
