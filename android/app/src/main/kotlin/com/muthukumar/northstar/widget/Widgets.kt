package com.muthukumar.northstar.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.LocalSize
import com.muthukumar.northstar.MainActivity
import com.muthukumar.northstar.NorthstarApp
import com.muthukumar.northstar.design.theme.NsMode
import com.muthukumar.northstar.design.theme.NsPalette
import com.muthukumar.northstar.design.theme.colorsFor
import com.muthukumar.northstar.design.tokens.NorthstarColors
import com.muthukumar.northstar.domain.todayView
import com.muthukumar.northstar.model.Palette
import com.muthukumar.northstar.model.Task
import com.muthukumar.northstar.model.ThemeChoice
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

/**
 * Home-screen widgets. Both read the in-memory store the app already holds (one user, one listener),
 * so they are as fresh as the app and work offline.
 *
 * Today: the progress ring around the north-star glyph (the same ring as the Today header: it fills as
 * tasks are done), the count, and the next open tasks with a tap-to-complete circle.
 * Quick add: one tap into Quick Add.
 */
class TodayWidget : GlanceAppWidget() {
    // Exact, not Responsive: Responsive reports the largest listed bucket that fits (at most 220dp tall), so a
    // taller widget was laid out for ~4 rows and left the rest of its height empty.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetData.load(context)
        val live = WidgetData.flow(context)
        // The session stays alive while the widget is visible: observe the store so taps and app edits show at once.
        provideContent {
            val data by live.collectAsState(initial)
            TodayContent(context, data)
        }
    }

    companion object {
        val WIDE = DpSize(250.dp, 110.dp)
    }
}

class QuickAddWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetData.load(context)
        val live = WidgetData.flow(context)
        provideContent {
            val data by live.collectAsState(initial)
            val c = data.colors
            val open = actionStartActivity(deepLink(context, "add"))
            if (LocalSize.current.width < 110.dp) {
                // One cell: just the gold +.
                Box(
                    GlanceModifier.fillMaxSize().clickable(open).semantics { contentDescription = "Add a task to Northstar" },
                    contentAlignment = Alignment.Center,
                ) { Image(ImageProvider(plusBitmap(c, 128)), null, GlanceModifier.size(52.dp)) }
                return@provideContent
            }
            Row(
                GlanceModifier.fillMaxSize().background(c.surface).cornerRadius(28.dp).padding(horizontal = 14.dp)
                    .clickable(open)
                    .semantics { contentDescription = "Add a task to Northstar" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(ImageProvider(plusBitmap(c, 64)), null, GlanceModifier.size(28.dp))
                Spacer(GlanceModifier.width(10.dp))
                Text("Add a task", style = TextStyle(color = ColorProvider(c.textSecondary), fontSize = 15.sp))
            }
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TodayWidget() }
class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = QuickAddWidget() }

/** What the widgets show, computed from the store and settings. */
internal data class WidgetData(
    val colors: NorthstarColors,
    val loaded: Boolean,
    val signedIn: Boolean,
    val done: Int,
    val total: Int,
    val northStar: Task?,
    val next: List<Task>,
    val today: LocalDate,
    val completing: Set<String> = emptySet(),
) {
    val progress get() = if (total == 0) 0f else done.toFloat() / total

    companion object {
        suspend fun load(context: Context): WidgetData {
            val container = (context.applicationContext as NorthstarApp).container
            val model = container.model
            val settings = withTimeoutOrNull(3_000) { model.settings.filter { it != null }.first() } ?: model.settings.value
            // A cold process (widget update with the app closed) needs a moment for the first snapshot.
            withTimeoutOrNull(6_000) { container.store.snapshot.filter { it.loaded }.first() }
            return compute(context, container, container.store.snapshot.value, settings).copy(completing = CompleteAction.completing.value)
        }

        fun flow(context: Context): kotlinx.coroutines.flow.Flow<WidgetData> {
            val container = (context.applicationContext as NorthstarApp).container
            return combine(container.store.snapshot, container.model.settings, container.model.today, CompleteAction.completing) { snap, settings, _, busy ->
                compute(context, container, snap, settings).copy(completing = busy)
            }
        }

        private fun compute(context: Context, container: com.muthukumar.northstar.AppContainer,
                            snap: com.muthukumar.northstar.data.StoreSnapshot, settings: com.muthukumar.northstar.model.Settings?): WidgetData {
            val night = when (settings?.theme ?: ThemeChoice.Night) {
                ThemeChoice.Night -> true
                ThemeChoice.Daylight -> false
                ThemeChoice.System -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            }
            val palette = if (settings?.palette == Palette.Geist) NsPalette.Geist else NsPalette.Northstar
            val colors = colorsFor(palette, if (night) NsMode.Night else NsMode.Daylight)
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val view = todayView(snap.tasks.values, today)
            val done = snap.tasks.values.count { it.isDone && it.completedAt?.atZone(zone)?.toLocalDate() == today }
            return WidgetData(
                colors = colors, loaded = snap.loaded,
                signedIn = container.auth.state.value is com.muthukumar.northstar.data.AuthState.SignedIn,
                // Same count as the Today header, so the two rings always agree.
                done = done, total = done + view.openCount, northStar = view.northStar,
                next = (view.fromEarlier + view.today + view.evening + view.comingUp), today = today,
            )
        }
    }
}

@Composable
private fun TodayContent(context: Context, d: WidgetData) {
    val c = d.colors
    val size = LocalSize.current
    val openApp = actionStartActivity(deepLink(context, "open/today"))
    val ringPx = 160
    val ring = ImageProvider(ringBitmap(c, d.progress, ringPx))
    val summary = when {
        !d.signedIn -> "Sign in to Northstar"
        !d.loaded -> "Loading…"
        d.total == 0 -> "Nothing planned"
        d.done == d.total -> "All clear"
        else -> "${d.done} of ${d.total} done"
    }

    if (size.width < TodayWidget.WIDE.width) {
        // Small: just the ring and the count.
        Column(
            GlanceModifier.fillMaxSize().background(c.canvas).cornerRadius(24.dp).padding(12.dp).clickable(openApp)
                .semantics { contentDescription = "Today: $summary" },
            horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(ring, null, GlanceModifier.size(56.dp))
            Spacer(GlanceModifier.height(8.dp))
            Text(if (d.total == 0 || !d.loaded) summary else "${d.done}/${d.total}",
                style = TextStyle(color = ColorProvider(c.text), fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        }
        return
    }

    Column(GlanceModifier.fillMaxSize().background(c.canvas).cornerRadius(24.dp).padding(14.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.defaultWeight().clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
                Image(ring, null, GlanceModifier.size(36.dp))
                Spacer(GlanceModifier.width(10.dp))
                Column {
                    Text("Today", style = TextStyle(color = ColorProvider(c.text), fontSize = 17.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Text(summary, style = TextStyle(color = ColorProvider(c.textSecondary), fontSize = 12.sp), maxLines = 1)
                }
            }
            Image(
                ImageProvider(plusBitmap(c, 96)), "Add a task",
                GlanceModifier.size(36.dp).clickable(actionStartActivity(deepLink(context, "add"))),
            )
        }
        val rows = listOfNotNull(d.northStar) + d.next
        if (rows.isEmpty()) {
            Spacer(GlanceModifier.height(10.dp))
            Text(if (d.done > 0) "Everything for today is done." else "Add something, or enjoy the space.",
                style = TextStyle(color = ColorProvider(c.textTertiary), fontSize = 13.sp), maxLines = 2)
        } else {
            Spacer(GlanceModifier.height(4.dp))
            // A scrolling list that takes all the height left under the header. Counting rows against LocalSize left a
            // blank strip at the bottom: launchers report a smaller size than they draw.
            LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(rows, itemId = { it.id.hashCode().toLong() }) { t ->
                    TaskLine(context, c, t, isStar = t.id == d.northStar?.id, late = t.due?.isBefore(d.today) == true, completing = t.id in d.completing)
                }
            }
        }
    }
}

@Composable
private fun TaskLine(context: Context, c: NorthstarColors, t: Task, isStar: Boolean, late: Boolean, completing: Boolean) {
    Row(GlanceModifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        // 44dp target for the 20dp circle; it turns into a check at once while the completion is written.
        Box(
            GlanceModifier.size(width = 44.dp, height = 40.dp).clickable(actionRunCallback<CompleteAction>(actionParametersOf(CompleteAction.TaskId to t.id))),
            contentAlignment = Alignment.CenterStart,
        ) {
            val ring = if (t.priority == 1) c.priority1 else c.textTertiary
            Image(ImageProvider(if (completing) checkBitmap(c, 48) else circleBitmap(ring, 48)),
                if (completing) "Completed ${t.title}" else "Complete ${t.title}", GlanceModifier.padding(start = 6.dp).size(22.dp))
        }
        Text(
            t.title,
            style = TextStyle(color = ColorProvider(if (completing) c.textTertiary else if (isStar) c.accentInk else c.text), fontSize = 14.sp,
                fontWeight = if (isStar) FontWeight.Medium else FontWeight.Normal,
                textDecoration = if (completing) androidx.glance.text.TextDecoration.LineThrough else null),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(
                deepLink(context, "open/${t.id}").putExtra(MainActivity.EXTRA_TASK, t.id))),
        )
        if (late) Text("late", style = TextStyle(color = ColorProvider(c.danger), fontSize = 11.sp), modifier = GlanceModifier.padding(start = 6.dp))
    }
}

/** Completing from the widget: same op as the app (recurring tasks schedule their next one). */
class CompleteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskId] ?: return
        // Show the check straight away (the live session re-renders from [completing]); the row leaves after a beat,
        // like the 1.2 s hold in the app.
        completing.update { it + id }
        runCatching { TodayWidget().updateAll(context) }
        try {
            val container = (context.applicationContext as NorthstarApp).container
            // A cold process (app closed) has to sign in and read the cache first.
            withTimeoutOrNull(8_000) { container.store.snapshot.filter { it.loaded && id in it.tasks }.first() }
            val task = container.model.task(id) ?: return
            kotlinx.coroutines.delay(700)
            container.model.setDone(task, true, hold = false)
        } finally {
            completing.update { it - id }
            runCatching { TodayWidget().updateAll(context) }
        }
    }
    companion object {
        val TaskId = ActionParameters.Key<String>("taskId")
        /** Tasks tapped in the widget whose completion is being written. */
        internal val completing = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    }
}

/** Keeps the widgets in step with the store while the process is alive (debounced). */
object WidgetSync {
    @OptIn(FlowPreview::class)
    fun start(context: Context, container: com.muthukumar.northstar.AppContainer) {
        val app = context.applicationContext
        container.scope.launch {
            combine(container.store.snapshot, container.model.settings, container.model.today) { s, st, day ->
                if (!s.loaded) null else {
                    val zone = ZoneId.systemDefault()
                    val v = todayView(s.tasks.values, day)
                    val done = s.tasks.values.count { it.isDone && it.completedAt?.atZone(zone)?.toLocalDate() == day }
                    listOf(st?.theme, st?.palette, done, v.all.map { it.id to it.title + it.priority + it.due }).hashCode()
                }
            }.filter { it != null }.distinctUntilChanged().debounce(800).collect {
                runCatching { TodayWidget().updateAll(app); QuickAddWidget().updateAll(app) }
            }
        }
    }
}

internal fun deepLink(context: Context, path: String): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("northstar://$path"), context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

// ---------------------------------------------------------------- bitmaps (Glance has no Canvas)

/** The Today ring: track, progress arc from 12 o'clock, and the four-point star in the middle. */
internal fun ringBitmap(c: NorthstarColors, progress: Float, px: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    val sw = px * 0.07f
    val r = RectF(sw / 2, sw / 2, px - sw / 2, px - sw / 2)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND }
    p.color = c.line.toArgb(); cv.drawArc(r, 0f, 360f, false, p)
    if (progress > 0f) { p.color = c.accentInk.toArgb(); cv.drawArc(r, -90f, 360f * progress.coerceIn(0f, 1f), false, p) }
    // Star: ic_star's path (viewport 24) scaled to ~45% of the ring.
    val s = px * 0.45f / 18.72f
    val ox = px / 2f - 12f * s; val oy = px / 2f - 10.8f * s
    fun x(v: Float) = ox + v * s
    fun y(v: Float) = oy + v * s
    val star = Path().apply {
        moveTo(x(12f), y(1.44f))
        quadTo(x(12.96f), y(11.04f), x(20.16f), y(12f)); quadTo(x(12.96f), y(12.96f), x(12f), y(20.16f))
        quadTo(x(11.04f), y(12.96f), x(3.84f), y(12f)); quadTo(x(11.04f), y(11.04f), x(12f), y(1.44f)); close()
    }
    cv.drawPath(star, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.accent.toArgb(); style = Paint.Style.FILL })
    return bmp
}

private fun circleBitmap(color: Color, px: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val sw = px * 0.09f
    Canvas(bmp).drawCircle(px / 2f, px / 2f, px / 2f - sw, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = sw; this.color = color.toArgb()
    })
    return bmp
}

/** Filled gold circle with a check: a task tapped done in the widget. */
private fun checkBitmap(c: NorthstarColors, px: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    cv.drawCircle(px / 2f, px / 2f, px / 2f - px * 0.045f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.accent.toArgb() })
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = c.onAccent.toArgb(); style = Paint.Style.STROKE; strokeWidth = px * 0.09f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    cv.drawPath(Path().apply { moveTo(px * 0.30f, px * 0.52f); lineTo(px * 0.44f, px * 0.66f); lineTo(px * 0.71f, px * 0.37f) }, p)
    return bmp
}

private fun plusBitmap(c: NorthstarColors, px: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    cv.drawCircle(px / 2f, px / 2f, px / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.accent.toArgb() })
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.onAccent.toArgb(); strokeWidth = px * 0.075f; strokeCap = Paint.Cap.ROUND }
    val a = px * 0.3f
    cv.drawLine(a, px / 2f, px - a, px / 2f, p); cv.drawLine(px / 2f, a, px / 2f, px - a, p)
    return bmp
}
