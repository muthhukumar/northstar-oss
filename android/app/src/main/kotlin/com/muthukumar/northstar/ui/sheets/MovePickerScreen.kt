package com.muthukumar.northstar.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.ColorDot
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsTextField
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.ui.common.of
import com.muthukumar.northstar.ui.nav
import com.muthukumar.northstar.ui.organise.AreaEditorSheet
import com.muthukumar.northstar.ui.organise.ProjectEditorSheet

/** What the Move screen should show and who to tell. Set by [pickPlace], read by [MovePickerScreen]. */
class MoveRequest(
    val projectId: String?, val areaId: String?, val sectionId: String?,
    val onPick: (projectId: String?, areaId: String?, sectionId: String?) -> Unit,
)

/** Opens the Move screen; [onPick] runs after it has slid away, so the screen underneath animates on its own. */
fun pickPlace(
    model: AppModel, nav: com.muthukumar.northstar.ui.AppNav,
    projectId: String?, areaId: String?, sectionId: String? = null,
    onPick: (projectId: String?, areaId: String?, sectionId: String?) -> Unit,
) {
    model.moveRequest = MoveRequest(projectId, areaId, sectionId, onPick)
    nav.push(com.muthukumar.northstar.ui.Route.MovePicker)
}

/** The route: shows the pending [MoveRequest], then slides away and reports the choice. */
@Composable
fun MovePickerScreen(model: AppModel) {
    val nav = nav()
    val req = remember { model.moveRequest }
    if (req == null) { LaunchedEffectPop(); return }
    MovePickerContent(model, req.projectId, req.areaId, req.sectionId,
        onBack = { model.moveRequest = null; nav.pop() },
        onChoose = { p, a, s -> model.moveRequest = null; nav.pop(); model.afterTransition { req.onPick(p, a, s) } })
}

/** Full-screen "Move to": existing places, plus creating a new project or area on the spot. */
@Composable
fun MovePickerContent(
    model: AppModel, currentProject: String?, currentArea: String?, currentSection: String?,
    onBack: () -> Unit, onChoose: (String?, String?, String?) -> Unit,
) {
    val c = Ns.colors
    val ui by model.ui.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var create by remember { mutableIntStateOf(0) } // 1 project, 2 area
    val q = query.trim().lowercase()
    fun hit(name: String) = q.isEmpty() || name.lowercase().contains(q)
    fun choose(p: String?, a: String?, s: String?) = onChoose(p, a, s)
    val areas = ui.snapshot.areas
    val projects = ui.snapshot.projects

    Column(Modifier.fillMaxSize().background(c.canvas).imePadding()) {
        NsHeader("Move to", large = false, onBack = onBack)
        NsTextField(query, { query = it }, placeholder = "Search areas and projects", modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
            fun projectRows(scope: androidx.compose.foundation.lazy.LazyListScope, p: Project, indent: Dp) {
                scope.item(key = "p-" + p.id) {
                    PlaceRow(p.name, { choose(p.id, p.areaId, null) }, Modifier.animateItem(), indent = indent,
                        selected = currentProject == p.id && currentSection == null, leading = { ColorDot(c.of(p.color), size = 8.dp) })
                }
                p.sections.sortedBy { it.order }.forEach { s ->
                    scope.item(key = "s-" + s.id) {
                        PlaceRow(s.name, { choose(p.id, p.areaId, s.id) }, Modifier.animateItem(), indent = indent + 20.dp, kind = PlaceKind.Section,
                            selected = currentProject == p.id && currentSection == s.id,
                            leading = { com.muthukumar.northstar.design.components.NsIcon(NsIcons.List, tint = c.textTertiary, size = 14.dp) })
                    }
                }
            }
            if (hit("inbox")) item(key = "inbox") {
                PlaceRow("Inbox", { choose(null, null, null) }, Modifier.animateItem(), selected = currentProject == null && currentArea == null,
                    leading = { com.muthukumar.northstar.design.components.NsIcon(NsIcons.Inbox, tint = c.textSecondary, size = 18.dp) })
            }
            projects.filter { it.areaId == null && !it.completed && hit(it.name) }.forEach { p -> projectRows(this, p, 0.dp) }
            areas.forEach { a ->
                val ps = projects.filter { it.areaId == a.id && !it.completed && (hit(it.name) || hit(a.name)) }
                if (hit(a.name) || ps.isNotEmpty()) item(key = "a-" + a.id) {
                    PlaceRow(a.name, { choose(null, a.id, null) }, Modifier.animateItem().padding(top = 12.dp), kind = PlaceKind.Area,
                        selected = currentProject == null && currentArea == a.id, leading = { ColorDot(c.of(a.color), size = 10.dp) })
                }
                ps.forEach { p -> projectRows(this, p, 18.dp) }
            }
        }
        com.muthukumar.northstar.design.components.NsDivider()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NsButton("New project", { create = 1 }, Modifier.weight(1f), kind = NsButtonKind.Secondary, icon = NsIcons.Folder)
            NsButton("New area", { create = 2 }, Modifier.weight(1f), kind = NsButtonKind.Secondary, icon = NsIcons.Layers)
        }
    }
    when (create) {
        1 -> ProjectEditorSheet(null, areas, currentArea, today, model::newId, { create = 0 }) { p ->
            model.saveProject(p); create = 0; choose(p.id, p.areaId, null)
        }
        2 -> AreaEditorSheet(null, model::newId, { create = 0 }) { a ->
            model.saveArea(a); create = 0; choose(null, a.id, null)
        }
    }
}

@Composable
private fun LaunchedEffectPop() {
    val nav = nav()
    androidx.compose.runtime.LaunchedEffect(Unit) { nav.pop() }
}

private enum class PlaceKind { Area, Project, Section }

/** A row in the Move list: areas lead their group, projects sit under them, sections are lighter and tighter. */
@Composable
private fun PlaceRow(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, indent: Dp = 0.dp, kind: PlaceKind = PlaceKind.Project,
    selected: Boolean = false, leading: @Composable () -> Unit,
) {
    val c = Ns.colors
    val bg by androidx.compose.animation.animateColorAsState(if (selected) c.surface else androidx.compose.ui.graphics.Color.Transparent,
        androidx.compose.animation.core.tween(200), label = "placeBg")
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.98f else 1f,
        androidx.compose.animation.core.spring(stiffness = 900f), label = "placePress")
    Row(
        modifier.fillMaxWidth().padding(start = indent)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .height(if (kind == PlaceKind.Section) 40.dp else 46.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(com.muthukumar.northstar.design.tokens.NsRadius.radiusSm))
            .background(bg)
            .clickable(interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.foundation.layout.Box(Modifier.size(18.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { leading() }
        androidx.compose.material3.Text(
            label, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            style = when (kind) { PlaceKind.Area -> Ns.type.bodyStrong; PlaceKind.Project -> Ns.type.body; PlaceKind.Section -> Ns.type.callout },
            color = if (kind == PlaceKind.Section) c.textSecondary else c.text,
        )
        androidx.compose.animation.AnimatedVisibility(selected, enter = androidx.compose.animation.scaleIn() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()) {
            com.muthukumar.northstar.design.components.NsIcon(NsIcons.Check, tint = c.accent, size = 18.dp)
        }
    }
}
