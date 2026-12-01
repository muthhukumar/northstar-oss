package com.muthukumar.northstar.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.muthukumar.northstar.MainActivity
import com.muthukumar.northstar.NorthstarApp
import com.muthukumar.northstar.R
import com.muthukumar.northstar.domain.todayView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate

/** Posts reminder and planning notifications, and handles their Done / Snooze actions. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                when (intent.action) {
                    ACTION_FIRE -> fire(context, intent)
                    ACTION_DONE, ACTION_SNOOZE -> act(context, intent)
                }
            } finally { pending.finish() }
        }
    }

    private suspend fun fire(context: Context, intent: Intent) {
        Notifications.ensureChannels(context)
        val key = intent.getStringExtra("key") ?: return
        if (key == ReminderScheduler.PLANNING) {
            val model = (context.applicationContext as NorthstarApp).container.model
            val ui = withTimeoutOrNull(6_000) { model.ui.first { it.snapshot.loaded } }
            val body = ui?.let {
                val v = todayView(it.viewTasks, LocalDate.now())
                val today = v.today.size + v.evening.size + (if (v.northStar != null) 1 else 0)
                listOfNotNull(
                    if (today == 0) "Nothing planned yet" else "$today for today",
                    v.fromEarlier.size.takeIf { n -> n > 0 }?.let { n -> "$n from earlier" },
                    if (v.northStar == null) "pick a north star" else null,
                ).joinToString(" · ")
            } ?: "Open Today and choose your north star."
            Notifications.post(context, key.hashCode(), Notifications.PLANNING, "Plan your day", body, null, actions = false)
            // Tomorrow's planning alarm is re-armed by the scheduler on its next pass; arm it now too in case the app isn't running.
            ReminderScheduler.load(context).firstOrNull { it.key == key }?.let {
                ReminderScheduler.arm(context, it.copy(at = it.at + 24 * 3_600_000L))
            }
            return
        }
        val taskId = intent.getStringExtra("taskId") ?: return
        Notifications.post(context, taskId.hashCode(), Notifications.REMINDERS,
            intent.getStringExtra("title").orEmpty(), intent.getStringExtra("body").orEmpty(), taskId, actions = true)
    }

    private suspend fun act(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra("taskId") ?: return
        NotificationManagerCompat.from(context).cancel(taskId.hashCode())
        val model = (context.applicationContext as NorthstarApp).container.model
        // The store may still be loading if the process was started just for this tap.
        val ui = withTimeoutOrNull(8_000) { model.ui.first { it.snapshot.loaded } } ?: return
        val task = ui.snapshot.tasks[taskId] ?: return
        if (!task.isOpen) return
        when (intent.action) {
            ACTION_DONE -> model.setDone(task, true, hold = false)
            ACTION_SNOOZE -> model.edit(task, task.copy(snoozedUntil = Instant.now().plusSeconds(3_600)), "Snoozed 1 hour")
        }
    }

    companion object {
        const val ACTION_FIRE = "com.muthukumar.northstar.REMINDER"
        const val ACTION_DONE = "com.muthukumar.northstar.DONE"
        const val ACTION_SNOOZE = "com.muthukumar.northstar.SNOOZE"
    }
}

/** Re-arms alarms after a reboot, an app update or a clock/time-zone change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = ReminderScheduler.rearm(context)
}

object Notifications {
    const val REMINDERS = "reminders"
    const val PLANNING = "planning"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Reminders you set on tasks"
        })
        nm.createNotificationChannel(NotificationChannel(PLANNING, "Morning planning", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "A nudge each morning to plan the day"
        })
    }

    fun openIntent(context: Context, taskId: String?): PendingIntent {
        val i = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .setData(Uri.parse("northstar://open/" + (taskId ?: "today")))
            .putExtra(MainActivity.EXTRA_TASK, taskId)
        return PendingIntent.getActivity(context, (taskId ?: "today").hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(context: Context, action: String, taskId: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, (action + taskId).hashCode(),
            Intent(context, AlarmReceiver::class.java).setAction(action).setData(Uri.parse("northstar://act/$taskId")).putExtra("taskId", taskId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun post(context: Context, id: Int, channel: String, title: String, body: String, taskId: String?, actions: Boolean) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33) return
        val b = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFF2C14E.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setCategory(if (channel == REMINDERS) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(if (channel == REMINDERS) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openIntent(context, taskId))
        if (actions && taskId != null) {
            b.addAction(0, "Done", action(context, AlarmReceiver.ACTION_DONE, taskId))
            b.addAction(0, "Snooze 1 h", action(context, AlarmReceiver.ACTION_SNOOZE, taskId))
        }
        NotificationManagerCompat.from(context).notify(id, b.build())
    }
}
