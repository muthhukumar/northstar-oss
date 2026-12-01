package com.muthukumar.northstar.ui.organise

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsChip
import com.muthukumar.northstar.design.components.NsIcon
import com.muthukumar.northstar.design.components.NsSheet
import com.muthukumar.northstar.design.components.NsTextField
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.Project
import com.muthukumar.northstar.model.ProjectColor
import com.muthukumar.northstar.ui.common.of
import com.muthukumar.northstar.ui.sheets.DateSheet
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Eight project colours as real swatches (never hex codes); the chosen one gets a ring and a tick. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorSwatches(selected: ProjectColor, onPick: (ProjectColor) -> Unit) {
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ProjectColor.entries.forEach { pc ->
            val on = pc == selected
            val scale by animateFloatAsState(if (on) 1f else 0.86f, Ns.motion.bouncy(), label = "swatch")
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .then(if (on) Modifier.border(2.dp, c.text, CircleShape) else Modifier)
                    .clickable(role = Role.RadioButton) { haptics.tick(); onPick(pc) }
                    .semantics { contentDescription = pc.name; this.selected = on }
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(32.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CircleShape).background(c.of(pc)), contentAlignment = Alignment.Center) {
                    if (on) NsIcon(NsIcons.Check, tint = c.canvas, size = 16.dp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorSheet(
    title: String, onDismiss: () -> Unit, saveLabel: String, canSave: Boolean, onSave: () -> Unit, autoFocus: Boolean = true,
    content: @Composable (focus: FocusRequester, submit: () -> Unit) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    // Focus only once the sheet has settled open, so the keyboard doesn't race the sheet (same as Quick Add).
    if (autoFocus) LaunchedEffect(state) {
        snapshotFlow { state.currentValue }.collect { if (it == SheetValue.Expanded) runCatching { focus.requestFocus() } }
    }
    val submit = { if (canSave) { onSave(); scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } } }
    NsSheet(onDismiss, state = state) {
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = Ns.type.title3, color = Ns.colors.text, modifier = Modifier.weight(1f))
            NsButton(saveLabel, { submit() }, enabled = canSave, small = true)
        }
        content(focus) { submit() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectEditorSheet(
    existing: Project?,
    areas: List<Area>,
    defaultAreaId: String?,
    today: LocalDate,
    newId: () -> String,
    onDismiss: () -> Unit,
    onSave: (Project) -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var color by remember { mutableStateOf(existing?.color ?: ProjectColor.entries[(System.currentTimeMillis() % 7).toInt()]) }
    var areaId by remember { mutableStateOf(existing?.areaId ?: defaultAreaId) }
    var deadline by remember { mutableStateOf(existing?.deadline) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var pickDeadline by remember { mutableStateOf(false) }
    EditorSheet(if (existing == null) "New project" else "Edit project", onDismiss, if (existing == null) "Create" else "Save", name.isNotBlank(), {
        onSave((existing ?: Project(newId(), "", order = System.currentTimeMillis().toDouble()))
            .copy(name = name.trim(), color = color, areaId = areaId, deadline = deadline, notes = notes.trim()))
    }, autoFocus = existing == null) { focus, submit ->
        NsTextField(name, { name = it }, Modifier.focusRequester(focus), label = "Name", placeholder = "e.g. Move flat", imeAction = ImeAction.Done, onIme = submit)
        Spacer(Modifier.height(16.dp))
        Text("Colour", style = Ns.type.caption, color = Ns.colors.textSecondary, modifier = Modifier.padding(bottom = 8.dp))
        ColorSwatches(color) { color = it }
        Spacer(Modifier.height(16.dp))
        Text("Area", style = Ns.type.caption, color = Ns.colors.textSecondary, modifier = Modifier.padding(bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NsChip("None", selected = areaId == null, onClick = { areaId = null })
            areas.forEach { a -> NsChip(a.name, selected = areaId == a.id, onClick = { areaId = a.id }) }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NsChip(deadline?.let { "Deadline " + DateLabels.relative(it, today) } ?: "Add deadline", icon = NsIcons.Flag, selected = deadline != null, onClick = { pickDeadline = true })
        }
        Spacer(Modifier.height(16.dp))
        NsTextField(notes, { notes = it }, label = "Notes", placeholder = "What does done look like?", singleLine = false, imeAction = ImeAction.Default)
    }
    if (pickDeadline) DateSheet("Deadline", deadline, today, onDismiss = { pickDeadline = false }) { d, _ -> deadline = d }
}

@Composable
fun AreaEditorSheet(existing: Area?, newId: () -> String, onDismiss: () -> Unit, onSave: (Area) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var color by remember { mutableStateOf(existing?.color ?: ProjectColor.Slate) }
    EditorSheet(if (existing == null) "New area" else "Edit area", onDismiss, if (existing == null) "Create" else "Save", name.isNotBlank(), {
        onSave((existing ?: Area(newId(), "", order = System.currentTimeMillis().toDouble())).copy(name = name.trim(), color = color))
    }, autoFocus = existing == null) { focus, submit ->
        NsTextField(name, { name = it }, Modifier.focusRequester(focus), label = "Name", placeholder = "e.g. Home, Work, Health", imeAction = ImeAction.Done, onIme = submit)
        Spacer(Modifier.height(16.dp))
        Text("Colour", style = Ns.type.caption, color = Ns.colors.textSecondary, modifier = Modifier.padding(bottom = 8.dp))
        ColorSwatches(color) { color = it }
    }
}

/** One-field sheet: new section, rename section. */
@Composable
fun NameSheet(title: String, initial: String, placeholder: String, saveLabel: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    EditorSheet(title, onDismiss, saveLabel, name.isNotBlank() && name != initial, { onSave(name.trim()) }) { focus, submit ->
        NsTextField(name, { name = it }, Modifier.focusRequester(focus), placeholder = placeholder, imeAction = ImeAction.Done, onIme = submit)
    }
}
