package com.muthukumar.northstar.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.NsDivider
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.ui.AppNav
import com.muthukumar.northstar.ui.SelectionState
import com.muthukumar.northstar.ui.sheets.DateSheet
import com.muthukumar.northstar.ui.sheets.PrioritySheet

private enum class BulkSheet { None, Date, Move, Priority }

/** E2: replaces the nav bar while selecting. Every action applies to all selected tasks with one Undo. */
@Composable
fun BulkBar(model: AppModel, selection: SelectionState, nav: AppNav) {
    val c = Ns.colors
    val ui = model.ui.value
    val today = model.today.value
    val tasks = selection.ids.mapNotNull { ui.snapshot.tasks[it] }
    var sheet by remember { mutableStateOf(BulkSheet.None) }
    val n = tasks.size
    Column(Modifier.fillMaxWidth().background(c.raised)) {
        NsDivider()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(72.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            NsIconButton(NsIcons.X, "Cancel selection", { selection.clear() })
            Text("$n selected", style = Ns.type.bodyStrong, color = c.text, modifier = Modifier.weight(1f).padding(start = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                NsIconButton(NsIcons.Calendar, "Schedule", { sheet = BulkSheet.Date }, tint = c.text)
                NsIconButton(NsIcons.FolderOpen, "Move", { sheet = BulkSheet.Move }, tint = c.text)
                NsIconButton(NsIcons.Flag, "Priority", { sheet = BulkSheet.Priority }, tint = c.text)
                NsIconButton(NsIcons.Check, "Complete", {
                    val ch = model.bulkComplete(tasks); selection.clear(); nav.undoable("Completed $n", ch)
                }, tint = c.accentInk)
                NsIconButton(NsIcons.Trash2, "Delete", {
                    val ch = model.bulkTrash(tasks); selection.clear(); nav.undoable("Deleted $n", ch)
                }, tint = c.danger)
            }
        }
    }
    when (sheet) {
        BulkSheet.None -> Unit
        BulkSheet.Date -> DateSheet("Due", null, today, allowSomeday = true, onDismiss = { sheet = BulkSheet.None }) { d, someday ->
            val ch = model.bulkEdit(tasks, "Date changed") { it.copy(due = d, someday = someday, evening = false) }
            selection.clear(); nav.undoable(if (someday) "$n moved to Someday" else "$n scheduled " + (d?.let { DateLabels.relative(it, today) } ?: "without a date"), ch)
        }
        BulkSheet.Move -> androidx.compose.runtime.LaunchedEffect(Unit) {
            sheet = BulkSheet.None
            com.muthukumar.northstar.ui.sheets.pickPlace(model, nav, null, null) { p, a, s ->
                val ch = model.bulkEdit(tasks, "Moved") { it.copy(projectId = p, areaId = a, sectionId = s) }
                selection.clear(); nav.undoable("Moved $n", ch)
            }
        }
        BulkSheet.Priority -> PrioritySheet(0, { sheet = BulkSheet.None }) { p ->
            val ch = model.bulkEdit(tasks, "Priority changed") { it.copy(priority = p) }
            selection.clear(); nav.undoable("Priority set for $n", ch)
        }
    }
}
