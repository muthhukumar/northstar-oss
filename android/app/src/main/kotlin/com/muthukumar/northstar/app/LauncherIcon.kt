package com.muthukumar.northstar.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.muthukumar.northstar.model.Palette

/**
 * Switches the launcher icon to match the palette by enabling one activity-alias and disabling
 * the other. Some launchers close the app when its launcher component changes, so MainActivity
 * calls this from onStop (the user has already left), never while the app is on screen.
 */
object LauncherIcon {
    private const val NS = "com.muthukumar.northstar"
    private val aliases = mapOf(Palette.Northstar to "$NS.IconNorthstar", Palette.Geist to "$NS.IconGeist")

    fun apply(context: Context, palette: Palette) {
        val pm = context.packageManager
        val want = aliases.getValue(palette)
        val current = aliases.values.firstOrNull { enabled(context, it) }
        if (current == want) return
        // Enable the new one first so there is never a moment with no launcher entry.
        set(context, want, true)
        aliases.values.filter { it != want }.forEach { set(context, it, false) }
    }

    private fun component(context: Context, cls: String) = ComponentName(context.packageName, cls)

    private fun enabled(context: Context, cls: String): Boolean =
        when (context.packageManager.getComponentEnabledSetting(component(context, cls))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            else -> cls.endsWith("IconNorthstar") // manifest default
        }

    private fun set(context: Context, cls: String, on: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            component(context, cls),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
}
