package com.muthukumar.northstar.app

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.muthukumar.northstar.model.Density
import com.muthukumar.northstar.model.HapticsLevel
import com.muthukumar.northstar.model.Settings
import com.muthukumar.northstar.model.ThemeChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalTime

private val Context.dataStore by preferencesDataStore("settings")

/** Device-local preferences (appearance, haptics, planning time). */
class SettingsRepo(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val palette = stringPreferencesKey("palette")
        val density = stringPreferencesKey("density")
        val haptics = stringPreferencesKey("haptics")
        val sparkle = booleanPreferencesKey("sparkle")
        val reduceMotion = stringPreferencesKey("reduceMotion")
        val autoRollover = booleanPreferencesKey("autoRollover")
        val planningTime = stringPreferencesKey("planningTime")
        val eveningStarts = stringPreferencesKey("eveningStarts")
        val reminderTime = stringPreferencesKey("reminderTime")
        val weekStart = stringPreferencesKey("weekStart")
        val restDays = stringPreferencesKey("restDays")
        val onboarded = booleanPreferencesKey("onboarded")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p -> read(p) }

    private fun read(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            theme = p[K.theme]?.let { runCatching { ThemeChoice.valueOf(it) }.getOrNull() } ?: d.theme,
            palette = p[K.palette]?.let { runCatching { com.muthukumar.northstar.model.Palette.valueOf(it) }.getOrNull() } ?: d.palette,
            density = p[K.density]?.let { runCatching { Density.valueOf(it) }.getOrNull() } ?: d.density,
            haptics = p[K.haptics]?.let { runCatching { HapticsLevel.valueOf(it) }.getOrNull() } ?: d.haptics,
            sparkle = p[K.sparkle] ?: d.sparkle,
            reduceMotion = p[K.reduceMotion]?.toBooleanStrictOrNull(),
            autoRollover = p[K.autoRollover] ?: d.autoRollover,
            planningTime = if (K.planningTime in p) p[K.planningTime].let { if (it == "off") null else runCatching { LocalTime.parse(it!!) }.getOrNull() } else d.planningTime,
            eveningStarts = p[K.eveningStarts]?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: d.eveningStarts,
            defaultReminderTime = p[K.reminderTime]?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: d.defaultReminderTime,
            weekStart = p[K.weekStart]?.let { runCatching { DayOfWeek.valueOf(it) }.getOrNull() } ?: d.weekStart,
            restDays = p[K.restDays]?.split(",")?.mapNotNull { runCatching { DayOfWeek.valueOf(it) }.getOrNull() }?.toSet() ?: d.restDays,
            onboarded = p[K.onboarded] ?: d.onboarded,
        )
    }

    suspend fun update(transform: (Settings) -> Settings) {
        context.dataStore.edit { p ->
            val s = transform(read(p))
            p[K.theme] = s.theme.name
            p[K.palette] = s.palette.name
            p[K.density] = s.density.name
            p[K.haptics] = s.haptics.name
            p[K.sparkle] = s.sparkle
            p[K.reduceMotion] = s.reduceMotion?.toString() ?: "system"
            p[K.autoRollover] = s.autoRollover
            p[K.planningTime] = s.planningTime?.toString() ?: "off"
            p[K.eveningStarts] = s.eveningStarts.toString()
            p[K.reminderTime] = s.defaultReminderTime.toString()
            p[K.weekStart] = s.weekStart.name
            p[K.restDays] = s.restDays.joinToString(",") { it.name }
            p[K.onboarded] = s.onboarded
        }
    }
}
