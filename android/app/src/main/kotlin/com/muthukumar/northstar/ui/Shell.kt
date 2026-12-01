package com.muthukumar.northstar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.material3.Text
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.data.AuthState
import com.muthukumar.northstar.design.components.LocalNsHapticsLevel
import com.muthukumar.northstar.design.components.LocalNsSparkle
import com.muthukumar.northstar.design.components.NsHapticsLevel
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.layout.navigationBars
import com.muthukumar.northstar.design.components.NsTabBar
import com.muthukumar.northstar.design.components.NsNavItem
import com.muthukumar.northstar.design.components.NsSnack
import com.muthukumar.northstar.design.components.NsSnackbarHost
import com.muthukumar.northstar.design.components.NsSnackbarState
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.design.theme.NsMode
import com.muthukumar.northstar.design.theme.NsTheme
import com.muthukumar.northstar.design.theme.systemReducedMotion
import com.muthukumar.northstar.domain.Change
import com.muthukumar.northstar.ui.common.BulkBar
import com.muthukumar.northstar.domain.inboxNeedsAttention
import com.muthukumar.northstar.model.Density
import com.muthukumar.northstar.model.HapticsLevel
import com.muthukumar.northstar.model.ThemeChoice
import com.muthukumar.northstar.ui.auth.AuthFlow
import com.muthukumar.northstar.ui.browse.BrowseScreen
import com.muthukumar.northstar.ui.detail.TaskDetailScreen
import com.muthukumar.northstar.ui.lists.AnytimeScreen
import com.muthukumar.northstar.ui.lists.InboxScreen
import com.muthukumar.northstar.ui.lists.LogbookScreen
import com.muthukumar.northstar.ui.lists.SomedayScreen
import com.muthukumar.northstar.ui.lists.TrashScreen
import com.muthukumar.northstar.ui.lists.UpcomingScreen
import com.muthukumar.northstar.ui.project.AreaScreen
import com.muthukumar.northstar.ui.project.ProjectScreen
import com.muthukumar.northstar.ui.project.TagScreen
import com.muthukumar.northstar.ui.settings.SettingsScreen
import com.muthukumar.northstar.ui.today.TodayScreen
import java.time.Instant
import kotlinx.coroutines.launch

/** Root: theme from settings, then the auth gate, then the main shell. */
@Composable
fun NorthstarRoot(model: AppModel) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val auth by model.auth.state.collectAsStateWithLifecycle()
    val s = settings
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val mode = when (s?.theme ?: ThemeChoice.Night) {
        ThemeChoice.Night -> NsMode.Night
        ThemeChoice.Daylight -> NsMode.Daylight
        ThemeChoice.System -> if (systemDark) NsMode.Night else NsMode.Daylight
    }
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        (view.context as? android.app.Activity)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = mode == NsMode.Daylight
                isAppearanceLightNavigationBars = mode == NsMode.Daylight
            }
        }
    }
    NsTheme(mode = mode, palette = if (s?.palette == com.muthukumar.northstar.model.Palette.Geist) com.muthukumar.northstar.design.theme.NsPalette.Geist else com.muthukumar.northstar.design.theme.NsPalette.Northstar, compact = s?.density == Density.Compact, reduceMotion = s?.reduceMotion ?: systemReducedMotion()) {
        CompositionLocalProvider(
            LocalNsHapticsLevel provides when (s?.haptics) { HapticsLevel.Subtle -> NsHapticsLevel.Subtle; HapticsLevel.Off -> NsHapticsLevel.Off; else -> NsHapticsLevel.Full },
            LocalNsSparkle provides (s?.sparkle ?: true),
            com.muthukumar.northstar.ui.sheets.LocalWeekStart provides (s?.weekStart ?: java.time.DayOfWeek.MONDAY),
        ) {
            Box(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
                val ui by model.ui.collectAsStateWithLifecycle()
                // First run: a new, empty account gets Setup (A5). An account that already has data skips it.
                val needsSetup = s != null && !s.onboarded && ui.snapshot.loaded && ui.snapshot.tasks.isEmpty() && ui.snapshot.areas.isEmpty() && ui.snapshot.projects.isEmpty()
                androidx.compose.runtime.LaunchedEffect(s?.onboarded, ui.snapshot.loaded, needsSetup) {
                    if (s != null && !s.onboarded && ui.snapshot.loaded && !needsSetup && auth is AuthState.SignedIn) model.updateSettings { it.copy(onboarded = true) }
                }
                val phase = when { s == null || auth is AuthState.Loading -> 0; auth is AuthState.SignedOut -> 1; needsSetup -> 3; else -> 2 }
                AnimatedContent(phase, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "gate") { p ->
                    when (p) {
                        0 -> Box(Modifier.fillMaxSize())
                        1 -> AuthFlow(model)
                        3 -> com.muthukumar.northstar.ui.auth.SetupScreen(model)
                        else -> MainShell(model)
                    }
                }
            }
        }
    }
}

/**
 * Serialises stack changes. NavDisplay can't handle a pop that lands while a push is still animating (or the
 * reverse): the leaving screen vanished and the returning one slid in over a blank area. A change that comes
 * mid-transition waits until the running one has finished, so quick taps and backs still all happen, in order.
 */
private class NavGate(private val scope: kotlinx.coroutines.CoroutineScope) {
    private var busyUntil = 0L
    private var pending = 0
    fun run(change: () -> Unit) {
        val now = android.os.SystemClock.uptimeMillis()
        val start = maxOf(now, busyUntil)
        busyUntil = start + NAV_MS + 30
        if (start == now && pending == 0) { change(); return }
        pending++
        scope.launch { kotlinx.coroutines.delay(start - now); pending--; change() }
    }
}

private class ShellNav(
    private val stacks: Map<Tab, SnapshotStateList<Route>>,
    private val tab: () -> Tab,
    private val onQuickAdd: (QuickAddDefaults) -> Unit,
    override val snack: NsSnackbarState,
    /** Undo lives in its own pill beside the tab bar, not in the snackbar. */
    private val undoPill: NsSnackbarState,
    private val undo: (Change) -> Unit,
    override val selection: SelectionState,
    private val gate: NavGate,
) : AppNav {
    override fun undoable(message: String, undo: () -> Unit) {
        undoPill.show(NsSnack(message, "Undo", onAction = undo))
    }
    override fun push(route: Route) { val st = stacks.getValue(tab()); gate.run { st.add(route) } }
    override fun pop() { val st = stacks.getValue(tab()); gate.run { if (st.size > 1) st.removeAt(st.lastIndex) } }
    override fun quickAdd(defaults: QuickAddDefaults) = onQuickAdd(defaults)
    override fun undoable(message: String, change: Change) {
        if (change.writes.isEmpty() && change.deletes.isEmpty()) return
        undoPill.show(NsSnack(message, "Undo", onAction = { undo(change) }))
    }
}

@Composable
private fun MainShell(model: AppModel) {
    var tab by remember { mutableStateOf(Tab.Today) }
    val stacks = remember { Tab.entries.associateWith { mutableStateListOf(it.root()) } }
    val navScope = androidx.compose.runtime.rememberCoroutineScope()
    val gate = remember { NavGate(navScope) }
    val snack = remember { NsSnackbarState() }
    val undoPill = remember { NsSnackbarState() }
    // The undo window runs here, so it keeps counting while the bar is hidden (keyboard, editor, selection).
    androidx.compose.runtime.LaunchedEffect(undoPill.current?.id) {
        val u = undoPill.current ?: return@LaunchedEffect
        kotlinx.coroutines.delay(u.durationMs); undoPill.dismiss(u.id)
    }
    val selection = remember { SelectionState() }
    // New task opens as a screen on the current tab (no sheet: the keyboard can come up at once).
    val openNew: (QuickAddDefaults) -> Unit = { d -> stacks.getValue(tab).let { st -> gate.run { if (st.last() !is Route.NewTask) st.add(Route.NewTask(d)) } } }
    val nav = remember { ShellNav(stacks, { tab }, { openNew(it) }, snack, undoPill, model::undo, selection, gate) }
    val ui by model.ui.collectAsStateWithLifecycle()
    val inboxDot = remember(ui) { inboxNeedsAttention(ui.snapshot.tasks.values, Instant.now()) }

    val current = stacks.getValue(tab)
    BackHandler(enabled = current.size == 1 && tab != Tab.Today && !selection.active) { tab = Tab.Today }
    BackHandler(enabled = selection.active) { selection.clear() }
    // Notification taps: go to Today, then open the task on top of it.
    val open by model.openRequest.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(open) {
        val req = open ?: return@LaunchedEffect
        tab = Tab.Today
        stacks.getValue(Tab.Today).let { while (it.size > 1) it.removeAt(it.lastIndex) }
        req.taskId?.let { stacks.getValue(Tab.Today).add(Route.Detail(it)) }
        if (req.search) stacks.getValue(Tab.Today).add(Route.Search())
        req.quickAdd?.let { stacks.getValue(Tab.Today).add(Route.NewTask(QuickAddDefaults(today = it.isEmpty(), text = it))) }
        model.consumeOpen()
    }
    var cameFromPicker by remember { mutableStateOf(false) }
    // Leaving a screen ends selection.
    androidx.compose.runtime.LaunchedEffect(tab, current.size) {
        // Opening the Move screen (and coming back from it) keeps a multi-select alive.
        if (current.last() is Route.MovePicker) cameFromPicker = true
        else if (cameFromPicker) cameFromPicker = false
        else selection.clear()
    }

    val goTab: (Tab) -> Unit = { t ->
        // Re-picking the current tab pops to its root.
        if (t == tab) stacks.getValue(t).let { while (it.size > 1) it.removeAt(it.lastIndex) }
        tab = t
    }

    CompositionLocalProvider(LocalAppNav provides nav, LocalAppModel provides model) {
        // The tab bar floats over the content (screens leave 96dp + the gesture bar free at the bottom), so
        // showing or hiding it never resizes the screen underneath.
        Box(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
            val tabMotion = Ns.motion
            AnimatedContent(tab, transitionSpec = { tabMotion.fadeThroughIn() + scaleIn(tween(210, 90, com.muthukumar.northstar.design.tokens.NsMotion.enter), 0.985f) togetherWith tabMotion.fadeThroughOut() }, label = "tab") { t ->
                TabStack(model, stacks.getValue(t), gate)
            }
            // The bar steps aside for the full-screen editor, while typing, and for the selection bar.
            val editorOpen = current.last().let { it is Route.NewTask || it is Route.MovePicker }
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            val typing = androidx.compose.foundation.layout.WindowInsets.isImeVisible
            val showIsland = !editorOpen && !typing && !selection.active

            val lift by androidx.compose.animation.core.animateDpAsState(if (showIsland) 80.dp else if (selection.active) 72.dp else 0.dp, Ns.motion.gentle(), label = "lift")
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = lift), horizontalAlignment = Alignment.CenterHorizontally) {
                SyncPill(model)
                NsSnackbarHost(snack)
            }

            androidx.compose.animation.AnimatedVisibility(
                showIsland,
                modifier = Modifier.align(Alignment.BottomCenter),
                // Leaves at once (the editor or keyboard covers it anyway); comes back with a spring as they go.
                enter = androidx.compose.animation.slideInVertically(if (Ns.motion.reduced) tween(0) else androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 500f, visibilityThreshold = androidx.compose.ui.unit.IntOffset.VisibilityThreshold)) { it } + fadeIn(tween(160, 40)),
                exit = androidx.compose.animation.ExitTransition.None,
                label = "island",
            ) {
                NsTabBar(
                    items = listOf(
                        NsNavItem("Inbox", "Inbox", NsIcons.Inbox, badge = if (inboxDot) 1 else 0),
                        NsNavItem("Today", "Today", null, northStar = true),
                        NsNavItem("Upcoming", "Upcoming", NsIcons.CalendarDays),
                        NsNavItem("Browse", "Browse", NsIcons.LayoutGrid),
                    ),
                    selected = tab.name,
                    onSelect = { goTab(Tab.valueOf(it)) },
                    onCapture = { openNew(defaultsFor(tab, stacks.getValue(tab).last())) },
                    undo = undoPill,
                    modifier = Modifier.navigationBarsPadding().padding(bottom = 10.dp),
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                selection.active && current.last() !is Route.MovePicker,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(150)) + androidx.compose.animation.slideInVertically { it / 2 },
                exit = fadeOut(tween(90)),
                label = "bulk",
            ) { BulkBar(model, selection, nav) }
        }
    }
}

/** Quick Add prefill: Today tab → today; inside a project → that project. */
private fun defaultsFor(tab: Tab, top: Route): QuickAddDefaults = when (top) {
    is Route.Project -> QuickAddDefaults(projectId = top.projectId)
    is Route.Area -> QuickAddDefaults(areaId = top.areaId)
    is Route.Tag -> QuickAddDefaults(tag = top.tag)
    else -> QuickAddDefaults(today = tab == Tab.Today)
}

@Composable
private fun TabStack(model: AppModel, stack: SnapshotStateList<Route>, gate: NavGate) {
    // Room for the hovering tab bar plus the gesture bar.
    val padding = PaddingValues(bottom = 96.dp + androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    NavDisplay(
        backStack = stack,
        onBack = { gate.run { if (stack.size > 1) stack.removeAt(stack.lastIndex) } },
        transitionSpec = { push() },
        popTransitionSpec = { pop() },
        predictivePopTransitionSpec = { pop() },
        entryProvider = { route ->
            val meta = if (route is Route.NewTask)
                NavDisplay.transitionSpec { rise() } + NavDisplay.popTransitionSpec { sink() } + NavDisplay.predictivePopTransitionSpec { sink() }
            else emptyMap()
            NavEntry(route, metadata = meta) {
                Box(Modifier.fillMaxSize().background(Ns.colors.canvas).then(if (route is Route.NewTask) Modifier else Modifier.imePadding())) { RouteContent(model, route, padding) }
            }
        },
    )
}

// Push/pop: both screens slide the full width together, fully opaque, so they never overlap. The old
// parallax (the screen underneath drifting a fifth, fading to 70%) relied on z-order to keep the leaving
// screen on top; when a transition was interrupted (quick taps, back mid-push) the returning screen could
// draw over the leaving one while still see-through, and both showed at once. Edge-to-edge slides look
// the same whichever screen is drawn on top.
// A fixed-length eased slide, not a spring: a spring's long tail made the last few pixels crawl, and when the
// first frame was slow (building the screen underneath) the jump-then-crawl read as a stutter.
private const val NAV_MS = 320
private val navEase = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f) // emphasized decelerate
private fun <T> navTween() = tween<T>(NAV_MS, easing = navEase)

private fun push(): ContentTransform =
    ContentTransform(
        slideInHorizontally(navTween()) { it },
        slideOutHorizontally(navTween()) { -it },
        targetContentZIndex = 1f,
    )

private fun pop(): ContentTransform =
    ContentTransform(
        slideInHorizontally(navTween()) { -it },
        slideOutHorizontally(navTween()) { it },
        targetContentZIndex = -1f,
    )

// New task rises from below like a sheet, but as a real, opaque screen: no cross-fade (two half-visible
// screens read as a glitch) and no settle wait before the keyboard. The screen underneath stays still.
private fun rise(): ContentTransform =
    ContentTransform(
        androidx.compose.animation.slideInVertically(tween(320, easing = navEase)) { it },
        fadeOut(tween(320), targetAlpha = 0.999f), // keeps the screen below drawn, unchanged, until the new one covers it
        targetContentZIndex = 1f,
    )

private fun sink(): ContentTransform =
    ContentTransform(
        androidx.compose.animation.EnterTransition.None,
        // Starts moving on the first frame (an accelerating curve left it parked under the returning nav bar).
        androidx.compose.animation.slideOutVertically(tween(280, easing = navEase)) { it },
        targetContentZIndex = -1f,
    )

@Composable
private fun RouteContent(model: AppModel, route: Route, padding: PaddingValues) {
    when (route) {
        Route.Today -> TodayScreen(model, padding)
        Route.Inbox -> InboxScreen(model, padding)
        Route.Upcoming -> UpcomingScreen(model, padding)
        Route.Browse -> BrowseScreen(model, padding)
        Route.Anytime -> AnytimeScreen(model, padding)
        Route.Someday -> SomedayScreen(model, padding)
        Route.Logbook -> LogbookScreen(model, padding)
        Route.Trash -> TrashScreen(model, padding)
        Route.Settings -> SettingsScreen(model, padding)
        is Route.Detail -> TaskDetailScreen(model, route.taskId, padding)
        is Route.Project -> ProjectScreen(model, route.projectId, padding)
        is Route.Area -> AreaScreen(model, route.areaId, padding)
        is Route.Tag -> TagScreen(model, route.tag, padding)
        is Route.Review -> com.muthukumar.northstar.ui.review.ReviewScreen(model, route.inbox)
        is Route.Search -> com.muthukumar.northstar.ui.find.SearchScreen(model, route.query, padding)
        is Route.Filter -> com.muthukumar.northstar.ui.find.FilterScreen(model, route.filterId, padding)
        is Route.FilterEdit -> com.muthukumar.northstar.ui.find.FilterBuilderScreen(model, route.filterId, route.query, padding)
        Route.Insights -> com.muthukumar.northstar.ui.review.InsightsScreen(model, padding)
        is Route.PlanDay -> com.muthukumar.northstar.ui.lists.PlanDayScreen(model, route.date, padding)
        Route.MovePicker -> com.muthukumar.northstar.ui.sheets.MovePickerScreen(model)
        Route.WeeklyReview -> com.muthukumar.northstar.ui.review.WeeklyReviewScreen(model, padding)
        is Route.NewTask -> com.muthukumar.northstar.ui.capture.NewTaskScreen(model, route.defaults)
    }
}



/**
 * J3: a quiet pill above the nav bar while offline (after a short grace period, so a cold start from cache
 * doesn't flash it) or when the backend rejects writes. Everything keeps working offline.
 */
@Composable
private fun SyncPill(model: AppModel, modifier: Modifier = Modifier) {
    val sync by model.store.sync.collectAsStateWithLifecycle()
    var offlineLong by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(sync.online) {
        offlineLong = false
        if (!sync.online) { kotlinx.coroutines.delay(4_000); offlineLong = true }
    }
    val message = when {
        sync.error != null -> "Couldn't sync. Changes are kept on this phone."
        offlineLong -> if (sync.pendingWrites) "Offline · changes will sync when you're back" else "You're offline. Changes are saved on this phone."
        else -> null
    }
    val c = Ns.colors
    androidx.compose.animation.AnimatedVisibility(
        message != null, modifier.padding(bottom = 12.dp),
        enter = fadeIn(tween(200)) + androidx.compose.animation.slideInVertically(Ns.motion.gentle()) { it },
        exit = fadeOut(tween(150)) + androidx.compose.animation.slideOutVertically(tween(150)) { it },
    ) {
        var last by remember { mutableStateOf("") }
        if (message != null) last = message
        androidx.compose.foundation.layout.Row(
            Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(if (sync.error != null) c.dangerSoft else c.infoSoft)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
            com.muthukumar.northstar.design.components.NsIcon(if (sync.error != null) NsIcons.TriangleAlert else NsIcons.CloudOff,
                tint = if (sync.error != null) c.danger else c.info, size = 16.dp)
            Text(last, style = Ns.type.footnote, color = c.text)
        }
    }
}
