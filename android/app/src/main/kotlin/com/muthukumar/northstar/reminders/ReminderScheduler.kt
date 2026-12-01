package com.muthukumar.northstar.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.domain.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Keeps the device's alarms in step with the tasks. Every time the task list or settings change
 * (debounced), it recomputes the full set of future alarms with the pure [Reminders.alarms], diffs
 * it against what it scheduled last time (persisted, so it survives process death and reboots),
 * cancels what went away and arms what is new. The morning planning alarm rides along.
 *
 * Exact alarms: USE_EXACT_ALARM on 33+, SCHEDULE_EXACT_ALARM (granted by default) on 31–32. If exact
 * alarms are ever unavailable it falls back to a 10-minute window instead of failing.
 */
class ReminderScheduler(private val context: Context) {

    @OptIn(FlowPreview::class)
    fun start(model: AppModel, scope: CoroutineScope) {
        scope.launch {
            combine(model.ui, model.settings) { ui, s -> ui to s }
                .filter { (ui, s) -> ui.snapshot.loaded && s != null }
                .debounce(400)
                .collect { (ui, s) ->
                    val zone = ZoneId.systemDefault()
                    val now = Instant.now()
                    val alarms = Reminders.alarms(ui.snapshot.tasks.values, now, s!!.defaultReminderTime, zone, LocalDate.now(zone))
                        .take(MAX_ALARMS)
                    reconcile(alarms.map { Planned(it.key, it.taskId, it.at.toEpochMilli(), it.title, it.body) } + listOfNotNull(planning(s.planningTime, zone)))
                }
        }
    }

    data class Planned(val key: String, val taskId: String?, val at: Long, val title: String, val body: String)

    private fun reconcile(next: List<Planned>) {
        val before = load(context)
        val nextKeys = next.associateBy { it.key }
        before.filter { old -> nextKeys[old.key]?.let { it.at != old.at || it.title != old.title || it.body != old.body } ?: true }
            .forEach { cancel(context, it) }
        val beforeByKey = before.associateBy { it.key }
        next.filter { beforeByKey[it.key] != it }.forEach { arm(context, it) }
        save(context, next)
    }

    private fun planning(time: LocalTime?, zone: ZoneId): Planned? {
        time ?: return null
        val now = java.time.ZonedDateTime.now(zone)
        var at = now.toLocalDate().atTime(time).atZone(zone)
        if (!at.isAfter(now)) at = at.plusDays(1)
        return Planned(PLANNING, null, at.toInstant().toEpochMilli(), "Plan your day", "")
    }

    companion object {
        const val PLANNING = "planning"
        private const val MAX_ALARMS = 200
        private const val PREFS = "northstar.alarms"

        fun intentFor(context: Context, p: Planned): PendingIntent {
            val i = Intent(context, AlarmReceiver::class.java)
                .setAction(AlarmReceiver.ACTION_FIRE)
                .setData(Uri.parse("northstar://alarm/" + Uri.encode(p.key)))
                .putExtra("key", p.key).putExtra("taskId", p.taskId).putExtra("title", p.title).putExtra("body", p.body)
            return PendingIntent.getBroadcast(context, p.key.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        fun arm(context: Context, p: Planned) {
            if (p.at <= System.currentTimeMillis()) return
            val am = context.getSystemService(AlarmManager::class.java)
            val pi = intentFor(context, p)
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.at, pi)
            else am.setWindow(AlarmManager.RTC_WAKEUP, p.at, 10 * 60_000L, pi)
        }

        fun cancel(context: Context, p: Planned) {
            context.getSystemService(AlarmManager::class.java).cancel(intentFor(context, p))
        }

        /** After a reboot, app update or clock change: re-arm what was planned, without loading any data. */
        fun rearm(context: Context) {
            val zone = ZoneId.systemDefault()
            load(context).forEach { p ->
                if (p.key == PLANNING && p.at <= System.currentTimeMillis()) {
                    // Missed while off: move it to the next occurrence of the same time.
                    val t = Instant.ofEpochMilli(p.at).atZone(zone).toLocalTime()
                    var at = LocalDate.now(zone).atTime(t).atZone(zone)
                    if (!at.isAfter(java.time.ZonedDateTime.now(zone))) at = at.plusDays(1)
                    arm(context, p.copy(at = at.toInstant().toEpochMilli()))
                } else arm(context, p)
            }
        }

        fun load(context: Context): List<Planned> {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("planned", null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Planned(o.getString("key"), o.optString("taskId").ifEmpty { null }, o.getLong("at"), o.getString("title"), o.getString("body"))
                }
            }.getOrDefault(emptyList())
        }

        private fun save(context: Context, list: List<Planned>) {
            val arr = JSONArray()
            list.forEach { arr.put(JSONObject().put("key", it.key).put("taskId", it.taskId ?: "").put("at", it.at).put("title", it.title).put("body", it.body)) }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("planned", arr.toString()).apply()
        }
    }
}
