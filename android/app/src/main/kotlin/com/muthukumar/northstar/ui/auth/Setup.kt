package com.muthukumar.northstar.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.design.components.NorthStarGlyph
import com.muthukumar.northstar.design.components.NsButton
import com.muthukumar.northstar.design.components.NsButtonKind
import com.muthukumar.northstar.design.components.NsChip
import com.muthukumar.northstar.design.components.NsListRow
import com.muthukumar.northstar.design.components.NsSwitch
import com.muthukumar.northstar.design.components.rememberNsHaptics
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.domain.DateLabels
import com.muthukumar.northstar.model.Area
import com.muthukumar.northstar.model.ProjectColor
import java.time.LocalTime

private val suggestions = listOf("Work" to ProjectColor.Sky, "Home" to ProjectColor.Sand, "Health" to ProjectColor.Sage,
    "Personal" to ProjectColor.Lilac, "Learning" to ProjectColor.Mint, "Money" to ProjectColor.Coral)

/**
 * A5 Setup, shown once to a new, empty account: pick a few areas, the morning planning time, and
 * (in context, with the reason) the notification permission. Everything can be changed later in Settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(model: AppModel) {
    val c = Ns.colors
    val haptics = rememberNsHaptics()
    var picked by remember { mutableStateOf(setOf("Work", "Home")) }
    var planning by remember { mutableStateOf<LocalTime?>(LocalTime.of(8, 0)) }
    var timeSheet by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var allowed by remember { mutableStateOf(com.muthukumar.northstar.ui.common.notificationsAllowed(context)) }
    val askNotifications = com.muthukumar.northstar.ui.common.rememberNotificationPermission { allowed = it }

    Column(
        Modifier.fillMaxSize().background(c.canvas).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
            Spacer(Modifier.height(48.dp))
            NorthStarGlyph(size = 32.dp)
            Spacer(Modifier.height(16.dp))
            Text("Set up Northstar", style = Ns.type.title1, color = c.text)
            Text("Three quick choices. You can change any of them in Settings.", style = Ns.type.callout, color = c.textSecondary,
                modifier = Modifier.padding(top = 6.dp))

            Spacer(Modifier.height(28.dp))
            Text("AREAS OF YOUR LIFE", style = Ns.type.overline, color = c.textTertiary)
            Text("Projects and tasks can live in an area. Pick a few to start.", style = Ns.type.footnote, color = c.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { (name, _) ->
                    val on = name in picked
                    NsChip(name, selected = on, icon = if (on) NsIcons.Check else null, onClick = {
                        haptics.toggle(!on)
                        picked = if (on) picked - name else picked + name
                    })
                }
            }

            Spacer(Modifier.height(28.dp))
            Text("MORNING PLANNING", style = Ns.type.overline, color = c.textTertiary)
            NsListRow(
                if (planning != null) "Nudge me at ${DateLabels.time(planning!!)}" else "No morning nudge",
                icon = NsIcons.Sunrise, chevron = false,
                onClick = if (planning != null) ({ timeSheet = true }) else null,
                trailing = { NsSwitch(planning != null, { v -> planning = if (v) LocalTime.of(8, 0) else null }, label = "Morning planning") },
                // Full-bleed row: let it reach past the 24dp column padding like rows elsewhere.
                modifier = Modifier.layout { m, cs ->
                    val bleed = 16.dp.roundToPx()
                    val p = m.measure(cs.copy(minWidth = cs.maxWidth + 2 * bleed, maxWidth = cs.maxWidth + 2 * bleed))
                    layout(cs.maxWidth, p.height) { p.place(-bleed, 0) }
                },
            )
            AnimatedVisibility(planning != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Text("One notification with what's on today. Tap the time to change it.", style = Ns.type.footnote, color = c.textSecondary)
            }

            Spacer(Modifier.height(28.dp))
            Text("REMINDERS", style = Ns.type.overline, color = c.textTertiary)
            Text("Northstar needs permission to notify you, so reminders and the morning nudge can reach you on time. Nothing else is sent.",
                style = Ns.type.footnote, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
            androidx.compose.animation.AnimatedContent(allowed, label = "notif") { on ->
                if (on) androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.muthukumar.northstar.design.components.NsIcon(NsIcons.CircleCheck, tint = c.accentInk, size = 18.dp)
                    Text("Notifications are allowed", style = Ns.type.callout, color = c.text)
                } else NsButton("Allow notifications", { askNotifications() }, kind = NsButtonKind.Secondary, icon = NsIcons.Bell)
            }

            Spacer(Modifier.height(40.dp))
            NsButton("Continue", {
                haptics.complete()
                suggestions.filter { it.first in picked }.forEachIndexed { i, (name, color) ->
                    model.saveArea(Area(model.newId(), name, color, order = i + 1.0))
                }
                model.updateSettings { it.copy(planningTime = planning, onboarded = true) }
            }, Modifier.fillMaxWidth())
            NsButton("Skip", { model.updateSettings { it.copy(onboarded = true) } }, Modifier.fillMaxWidth().padding(top = 8.dp), kind = NsButtonKind.Ghost)
            Spacer(Modifier.height(24.dp))
        }
    }
    if (timeSheet) com.muthukumar.northstar.ui.sheets.TimeSheet("Morning planning", planning, { timeSheet = false },
        help = "A nudge with what's on today.", removable = false) { t -> if (t != null) planning = t }
}
