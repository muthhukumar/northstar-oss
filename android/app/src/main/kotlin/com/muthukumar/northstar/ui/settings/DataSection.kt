package com.muthukumar.northstar.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.data.Transfer
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsListRow
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.components.NsSheet
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.ui.nav
import com.muthukumar.northstar.ui.sheets.rememberCloser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

private enum class ExportFormat(val label: String, val ext: String, val mime: String) {
    Json("Backup (JSON)", "json", "application/json"),
    Csv("Spreadsheet (CSV)", "csv", "text/csv"),
    Markdown("Readable list (Markdown)", "md", "text/markdown"),
}

/** Settings → Data: export (JSON backup / CSV / Markdown) and import with a preview before anything is written. */
@Composable
internal fun DataSection(model: AppModel) {
    val nav = nav()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var pendingFormat by remember { mutableStateOf(ExportFormat.Json) }
    var plan by remember { mutableStateOf<Pair<Transfer.Plan, String?>?>(null) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val format = pendingFormat
        busy = "export"
        scope.launch {
            val result = runCatching {
                val data = model.exportData()
                val text = when (format) {
                    ExportFormat.Json -> Transfer.exportJson(data, java.time.Instant.now())
                    ExportFormat.Csv -> Transfer.exportCsv(data, ZoneId.systemDefault())
                    ExportFormat.Markdown -> Transfer.exportMarkdown(data, LocalDate.now())
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } ?: error("unwritable")
                }
                data.tasks.count { it.status != com.muthukumar.northstar.model.TaskStatus.Trashed }
            }
            busy = null
            result.onSuccess { n -> nav.snack.show("Exported $n tasks") }
                .onFailure { nav.snack.show("Export failed. Check your connection and try again.") }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        busy = "import"
        scope.launch {
            val read = withContext(Dispatchers.IO) { runCatching { readText(context, uri) } }
            busy = null
            read.onFailure { nav.snack.show(it.message ?: "Couldn't read that file.") }
                .onSuccess { (name, text) ->
                    runCatching { model.planImport(text, name) }
                        .onSuccess { p -> if (p.tasks.isEmpty()) nav.snack.show("No tasks found in $name.") else plan = p to name }
                        .onFailure { e -> nav.snack.show((e as? Transfer.ImportError)?.message ?: "Couldn't read that file.") }
                }
        }
    }

    NsSectionHeader("Data")
    NsListRow("Export", icon = NsIcons.Download, value = if (busy == "export") "Exporting…" else null, onClick = { busy = "pick-export" })
    NsListRow("Import", icon = NsIcons.Upload, value = if (busy == "import") "Reading…" else "Todoist, TickTick, text", onClick = {
        importer.launch(arrayOf("application/json", "text/*", "text/csv", "text/comma-separated-values", "application/octet-stream"))
    })

    if (busy == "pick-export") ExportSheet({ busy = null }) { f ->
        pendingFormat = f
        busy = null
        exporter.launch("northstar-${LocalDate.now()}.${f.ext}")
    }
    plan?.let { (p, name) ->
        ImportPreview(p, name, onDismiss = { plan = null }) {
            val undo = model.applyImport(p)
            nav.undoable("Imported ${p.tasks.size} tasks", undo)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(onDismiss: () -> Unit, onPick: (ExportFormat) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    NsSheet(onDismiss, state = state) {
        Text("Export", style = Ns.type.title3, color = Ns.colors.text, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        Text("Everything, including the Logbook. A backup restores exactly; CSV opens in any spreadsheet.",
            style = Ns.type.callout, color = Ns.colors.textSecondary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
        Column(Modifier.padding(horizontal = 8.dp)) {
            ExportFormat.entries.forEach { f ->
                com.muthukumar.northstar.design.components.NsSheetOption(f.label, { close { onPick(f) } },
                    icon = if (f == ExportFormat.Json) NsIcons.Archive else NsIcons.FileText, value = ".${f.ext}")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportPreview(plan: Transfer.Plan, fileName: String?, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val c = Ns.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = rememberCloser(state, onDismiss)
    NsSheet(onDismiss, state = state) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Import ${plan.source.label}", style = Ns.type.title3, color = c.text)
            fileName?.let { Text(it, style = Ns.type.footnote, color = c.textTertiary) }
            Stat("${plan.openCount}", if (plan.openCount == 1) "open task" else "open tasks")
            if (plan.doneCount > 0) Stat("${plan.doneCount}", "completed, into the Logbook")
            val newProjects = plan.projects.size
            if (newProjects > 0) Stat("$newProjects", (if (newProjects == 1) "project · " else "projects · ") + plan.projects.take(3).joinToString(", ") { it.name } + if (newProjects > 3) " and more" else "")
            if (plan.areas.isNotEmpty()) Stat("${plan.areas.size}", if (plan.areas.size == 1) "area" else "areas")
            if (plan.filters.isNotEmpty()) Stat("${plan.filters.size}", "saved filters")
            if (plan.skipped > 0) Text("${plan.skipped} rows couldn't be read and will be left out.", style = Ns.type.callout, color = c.danger)
            if (plan.source == Transfer.Source.Northstar)
                Text("Tasks already here with the same id are replaced by the backup's version.", style = Ns.type.callout, color = c.textSecondary)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NsButton("Cancel", { close {} }, Modifier.weight(1f), kind = NsButtonKind.Secondary)
                NsButton("Import ${plan.tasks.size}", { close(onConfirm) }, Modifier.weight(1f), icon = NsIcons.Upload)
            }
        }
    }
}

@Composable
private fun Stat(n: String, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(n, style = Ns.type.body.copy(fontWeight = FontWeight.SemiBold), color = Ns.colors.accentInk, modifier = Modifier.padding(end = 2.dp))
        Text(label, style = Ns.type.body, color = Ns.colors.text)
    }
}

private fun readText(context: Context, uri: Uri): Pair<String?, String> {
    var name: String? = null
    var size = -1L
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) { name = c.getString(0); if (!c.isNull(1)) size = c.getLong(1) }
    }
    if (size > 20L * 1024 * 1024) throw IllegalArgumentException("That file is over 20 MB.")
    val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("unreadable")
    return name to text
}
