package com.muthukumar.northstar

import android.content.Context
import android.os.Build
import com.muthukumar.northstar.data.AuthService
import com.muthukumar.northstar.data.DemoAuthService
import com.muthukumar.northstar.data.DemoTaskStore
import com.muthukumar.northstar.data.FirebaseAuthService
import com.muthukumar.northstar.data.FirestoreTaskStore
import com.muthukumar.northstar.data.TaskStore
import com.muthukumar.northstar.domain.TaskOps
import com.muthukumar.northstar.app.AppModel
import com.muthukumar.northstar.app.SettingsRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

/** Manual DI: one place that builds the store and services for the chosen backend. */
class AppContainer(val context: Context) {
    val isDemo = BuildConfig.BACKEND == "demo"
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store: TaskStore = if (isDemo) DemoTaskStore() else FirestoreTaskStore()
    val auth: AuthService = if (isDemo) DemoAuthService() else FirebaseAuthService()
    val ops = TaskOps(device = "${Build.MANUFACTURER} ${Build.MODEL}".trim())
    val settings = SettingsRepo(context)
    val model = AppModel(store, auth, ops, settings, scope)
    val reminders = com.muthukumar.northstar.reminders.ReminderScheduler(context).also {
        com.muthukumar.northstar.reminders.Notifications.ensureChannels(context)
        it.start(model, scope)
    }
    init {
        com.muthukumar.northstar.widget.WidgetSync.start(context, this)
        com.muthukumar.northstar.app.LinkTitles.start(store, model, scope)
    }
}
