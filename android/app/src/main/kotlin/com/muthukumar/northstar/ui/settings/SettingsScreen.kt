package com.muthukumar.northstar.ui.settings

import androidx.compose.material3.Text
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.northstar.BuildConfig
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.data.AuthState
import com.muthukumar.northstar.design.components.NsHeader
import com.muthukumar.northstar.design.components.NsListRow
import com.muthukumar.northstar.design.components.NsSectionHeader
import com.muthukumar.northstar.design.components.NsSegmented
import com.muthukumar.northstar.design.components.NsSwitch
import com.muthukumar.northstar.design.icons.NsIcons
import com.muthukumar.northstar.design.theme.Ns
import com.muthukumar.northstar.model.Density
import com.muthukumar.northstar.model.HapticsLevel
import com.muthukumar.northstar.model.ThemeChoice
import com.muthukumar.northstar.ui.nav
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(model: AppModel, contentPadding: PaddingValues) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val auth by model.auth.state.collectAsStateWithLifecycle()
    val nav = nav()
    val s = settings ?: return
    Column(Modifier.fillMaxSize().background(Ns.colors.canvas)) {
        NsHeader("Settings", onBack = nav::pop)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding)) {
            val askNotifications = com.muthukumar.northstar.ui.common.rememberNotificationPermission()
            var timeFor by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
            NsSectionHeader("Appearance")
            PalettePicker(s.palette, s.theme) { p -> model.updateSettings { it.copy(palette = p) } }
            NsSegmented(if (s.palette == com.muthukumar.northstar.model.Palette.Geist) listOf("Dark", "Light", "System") else listOf("Night", "Daylight", "System"), s.theme.ordinal, { i -> model.updateSettings { it.copy(theme = ThemeChoice.entries[i]) } },
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth())
            NsListRow("Density", icon = NsIcons.Type, chevron = false)
            NsSegmented(listOf("Comfortable", "Compact"), s.density.ordinal, { i -> model.updateSettings { it.copy(density = Density.entries[i]) } },
                Modifier.padding(horizontal = 16.dp, vertical = 2.dp).fillMaxWidth())
            NsListRow("Completion sparkle", icon = NsIcons.Sparkles, chevron = false, trailing = {
                NsSwitch(s.sparkle, { v -> model.updateSettings { it.copy(sparkle = v) } }, label = "Completion sparkle")
            })
            NsListRow("Reduce motion", icon = NsIcons.SlidersHorizontal, chevron = false)
            NsSegmented(listOf("System", "On", "Off"), when (s.reduceMotion) { null -> 0; true -> 1; false -> 2 }, { i ->
                model.updateSettings { it.copy(reduceMotion = when (i) { 1 -> true; 2 -> false; else -> null }) }
            }, Modifier.padding(horizontal = 16.dp, vertical = 2.dp).fillMaxWidth())
            NsSectionHeader("Haptics")
            NsSegmented(listOf("Full", "Subtle", "Off"), s.haptics.ordinal, { i -> model.updateSettings { it.copy(haptics = HapticsLevel.entries[i]) } },
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth())
            NsSectionHeader("Days")
            NsListRow("Week starts on", icon = NsIcons.Calendar, chevron = false)
            val weekStarts = listOf(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.SUNDAY, java.time.DayOfWeek.SATURDAY)
            NsSegmented(listOf("Monday", "Sunday", "Saturday"), weekStarts.indexOf(s.weekStart).coerceAtLeast(0), { i ->
                model.updateSettings { it.copy(weekStart = weekStarts[i]) }
            }, Modifier.padding(horizontal = 16.dp, vertical = 2.dp).fillMaxWidth())
            NsListRow("Rest days", icon = NsIcons.Moon, chevron = false,
                value = if (s.restDays.isEmpty()) "None" else null)
            Text("Streaks pause on rest days instead of breaking.", style = Ns.type.caption, color = Ns.colors.textTertiary,
                modifier = Modifier.padding(horizontal = 16.dp))
            androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                com.muthukumar.northstar.ui.sheets.WeekdayPicker(s.restDays) { days -> model.updateSettings { it.copy(restDays = days) } }
            }
            NsListRow("Evening starts", icon = NsIcons.Sunset, value = com.muthukumar.northstar.domain.DateLabels.time(s.eveningStarts),
                onClick = { timeFor = "evening" })
            NsListRow("Move overdue to today", icon = NsIcons.ArrowRight, chevron = false, trailing = {
                NsSwitch(s.autoRollover, { v -> model.updateSettings { it.copy(autoRollover = v) } }, label = "Move overdue to today")
            })
            Text("Each morning, anything from earlier lands in Today on its own.", style = Ns.type.caption, color = Ns.colors.textTertiary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp))
            NsSectionHeader("Reminders")
            NsListRow("Morning planning", icon = NsIcons.Sunrise, chevron = false,
                value = s.planningTime?.let { com.muthukumar.northstar.domain.DateLabels.time(it) },
                onClick = if (s.planningTime != null) ({ timeFor = "planning" }) else null,
                trailing = {
                    NsSwitch(s.planningTime != null, { v ->
                        if (v) askNotifications()
                        model.updateSettings { it.copy(planningTime = if (v) java.time.LocalTime.of(8, 0) else null) }
                    }, label = "Morning planning")
                })
            NsListRow("Default reminder time", icon = NsIcons.AlarmClock, value = com.muthukumar.northstar.domain.DateLabels.time(s.defaultReminderTime),
                onClick = { timeFor = "default" })
            when (timeFor) {
                "planning" -> com.muthukumar.northstar.ui.sheets.TimeSheet("Morning planning", s.planningTime, { timeFor = null }, help = "A nudge with what's on today.", removable = false) { t ->
                    model.updateSettings { it.copy(planningTime = t) }
                }
                "evening" -> com.muthukumar.northstar.ui.sheets.TimeSheet("Evening starts", s.eveningStarts, { timeFor = null }, help = "Tasks with a time after this sit in This evening.", removable = false) { t ->
                    if (t != null) model.updateSettings { it.copy(eveningStarts = t) }
                }
                "default" -> com.muthukumar.northstar.ui.sheets.TimeSheet("Default reminder time", s.defaultReminderTime, { timeFor = null }, help = "Used for reminders on tasks without a time.", removable = false) { t ->
                    if (t != null) model.updateSettings { it.copy(defaultReminderTime = t) }
                }
            }
            DataSection(model)
            NsSectionHeader("Account")
            val account = (auth as? AuthState.SignedIn)?.account
            if (account != null && !account.verified) VerifyBanner(model, account.email)
            val email = account?.email.orEmpty()
            NsListRow(email.ifEmpty { "Signed in" }, icon = NsIcons.User, chevron = false)
            NsListRow("Sign out", icon = NsIcons.LogOut, onClick = { model.auth.signOut() }, chevron = false)
            NsSectionHeader("About")
            NsListRow("Version", icon = NsIcons.Info, value = BuildConfig.VERSION_NAME + if (BuildConfig.BACKEND == "demo") " · demo" else "", chevron = false)
        }
    }
}

/**
 * Two theme cards, each a live miniature drawn with that palette's real colours (never hex codes):
 * a task row with a check, a P1 flag, a selected row and the primary button.
 */
@Composable
private fun PalettePicker(selected: com.muthukumar.northstar.model.Palette, theme: ThemeChoice, onPick: (com.muthukumar.northstar.model.Palette) -> Unit) {
    val mode = Ns.mode
    val haptics = com.muthukumar.northstar.design.components.rememberNsHaptics()
    androidx.compose.foundation.layout.Row(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        com.muthukumar.northstar.model.Palette.entries.forEach { p ->
            val on = p == selected
            val colors = com.muthukumar.northstar.design.theme.colorsFor(
                if (p == com.muthukumar.northstar.model.Palette.Geist) com.muthukumar.northstar.design.theme.NsPalette.Geist else com.muthukumar.northstar.design.theme.NsPalette.Northstar, mode,
            )
            val ring by androidx.compose.animation.animateColorAsState(if (on) Ns.colors.focusRing else Ns.colors.line, Ns.motion.fast(), label = "ring")
            val scale by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0.97f, Ns.motion.bouncy(), label = "scale")
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(com.muthukumar.northstar.design.tokens.NsRadius.radiusLg)
            Column(
                Modifier.weight(1f)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .clip(shape)
                    .border(if (on) 2.dp else 1.dp, ring, shape)
                    .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { haptics.tick(); onPick(p) }
                    .semantics { this.selected = on; contentDescription = p.name + " theme" }
                    .background(colors.canvas)
                    .padding(12.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                MiniRow(colors, done = true, width = 0.7f, selected = false)
                MiniRow(colors, done = false, width = 0.55f, selected = true)
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(if (p == com.muthukumar.northstar.model.Palette.Geist) "Geist" else "Northstar", style = Ns.type.bodyStrong, color = colors.text, modifier = Modifier.weight(1f))
                    androidx.compose.foundation.layout.Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors.accent), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        com.muthukumar.northstar.design.components.NsIcon(NsIcons.Plus, tint = colors.onAccent, size = 16.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniRow(c: com.muthukumar.northstar.design.tokens.NorthstarColors, done: Boolean, width: Float, selected: Boolean) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(if (selected) c.accentSoft else c.surface).padding(8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        val circle = androidx.compose.foundation.shape.CircleShape
        androidx.compose.foundation.layout.Box(
            Modifier.size(14.dp).clip(circle).then(if (done) Modifier.background(c.accent) else Modifier.border(1.5.dp, c.priority1, circle)),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) { if (done) com.muthukumar.northstar.design.components.NsIcon(NsIcons.Check, tint = c.onAccent, size = 10.dp) }
        androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(width).size(height = 6.dp, width = 0.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp)).background(if (done) c.textTertiary else c.text))
    }
}


/** A4 (non-blocking): reminds you to verify the email; Resend has a visible cooldown instead of a late error. */
@Composable
private fun VerifyBanner(model: AppModel, email: String) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val nav = nav()
    var cooldown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(cooldown > 0) {
        while (cooldown > 0) { kotlinx.coroutines.delay(1000); cooldown-- }
    }
    com.muthukumar.northstar.design.components.NsBanner(
        "We sent a link to $email. Verifying lets you reset your password if you forget it.",
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        title = "Verify your email", icon = NsIcons.Mail,
    ) {
        com.muthukumar.northstar.design.components.NsButton(
            if (cooldown > 0) "Resend in ${cooldown}s" else "Resend", {
                scope.launch {
                    runCatching { model.auth.sendVerification() }
                        .onSuccess { cooldown = 60; nav.snack.show("Link sent to $email") }
                        .onFailure { nav.snack.show(it.message ?: "Couldn't send the link. Try again shortly.") }
                }
            }, small = true, kind = com.muthukumar.northstar.design.components.NsButtonKind.Secondary, enabled = cooldown == 0)
        com.muthukumar.northstar.design.components.NsButton("I've verified", {
            scope.launch {
                runCatching { model.auth.reload() }
                val ok = (model.auth.state.value as? AuthState.SignedIn)?.account?.verified == true
                nav.snack.show(if (ok) "Email verified" else "Not verified yet. Open the link in the email first.")
            }
        }, small = true, kind = com.muthukumar.northstar.design.components.NsButtonKind.Ghost)
    }
}
