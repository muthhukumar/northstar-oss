package com.muthukumar.northstar.ui.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.NsIcon
import com.muthukumar.northstar.design.components.NsIconButton
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.model.Attachment
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.ui.AppNav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_BYTES = 25L * 1024 * 1024

/** Picker launcher for Task detail: reads the file off the main thread, then hands it to the model. */
@Composable
internal fun rememberAttachPicker(model: AppModel, task: () -> Task, nav: AppNav): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val picked = withContext(Dispatchers.IO) { runCatching { read(context, uri) } }
            picked.onSuccess { f ->
                if (f == null) nav.snack.show("That file is over 25 MB.")
                else model.attach(task(), f.name, f.mime, f.bytes, context.cacheDir) { msg -> nav.snack.show(msg) }
            }.onFailure { nav.snack.show("Couldn't read that file.") }
        }
    }
    return { launcher.launch(arrayOf("*/*")) }
}

private class Picked(val name: String, val mime: String, val bytes: ByteArray)

private fun read(context: Context, uri: Uri): Picked? {
    val cr = context.contentResolver
    var name = "file"
    var size = -1L
    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            c.getString(0)?.let { name = it }
            if (!c.isNull(1)) size = c.getLong(1)
        }
    }
    if (size > MAX_BYTES) return null
    val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: error("unreadable")
    if (bytes.size > MAX_BYTES) return null
    return Picked(name, cr.getType(uri) ?: "application/octet-stream", bytes)
}

@Composable
internal fun AttachmentRow(model: AppModel, task: Task, a: Attachment, nav: AppNav, modifier: Modifier = Modifier) {
    val c = Ns.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uploading by model.uploading.collectAsStateWithLifecycle()
    val busy = a.id in uploading
    val icon = when {
        a.mime.startsWith("image/") -> NsIcons.Eye
        a.mime.startsWith("text/") || a.mime.contains("pdf") || a.mime.contains("document") -> NsIcons.FileText
        else -> NsIcons.Paperclip
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClickLabel = "Open ${a.name}") {
            scope.launch {
                runCatching { model.openAttachment(a, context.cacheDir) }
                    .onSuccess { f -> open(context, f, a.mime) { nav.snack.show("No app on this phone opens ${a.mime}.") } }
                    .onFailure { nav.snack.show(if (busy) "Still uploading…" else "Couldn't open ${a.name}. Check your connection.") }
            }
        }.padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(c.surface), contentAlignment = Alignment.Center) {
            if (busy) UploadSpinner() else NsIcon(icon, tint = c.textSecondary, size = 16.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(a.name, style = Ns.type.callout, color = c.text, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            Text(if (busy) "Uploading · ${size(a.sizeBytes)}" else size(a.sizeBytes), style = Ns.type.caption, color = c.textTertiary)
        }
        NsIconButton(NsIcons.X, "Remove ${a.name}", {
            nav.undoable("Removed ${a.name}", model.detach(task, a))
        }, tint = c.textTertiary)
    }
}

@Composable
private fun UploadSpinner() {
    val c = Ns.colors
    val t = rememberInfiniteTransition(label = "upload")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "spin")
    Canvas(Modifier.size(16.dp)) {
        val sw = 2.dp.toPx()
        drawArc(c.accentInk, angle, 100f, false, Offset(sw / 2, sw / 2), androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
    }
}

private fun size(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "${b / 1024} KB"
    else -> "%.1f MB".format(b / 1024.0 / 1024.0)
}

private fun open(context: Context, file: java.io.File, mime: String, onNoApp: () -> Unit) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { context.startActivity(Intent.createChooser(intent, file.name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
    catch (_: ActivityNotFoundException) { onNoApp() }
}
