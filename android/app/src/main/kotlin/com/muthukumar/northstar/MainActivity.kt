package com.muthukumar.northstar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.muthukumar.northstar.ui.NorthstarRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val container = (application as NorthstarApp).container
        val splash = installSplashScreen()
        // Hold the splash until settings are read, so the first frame has the right theme.
        splash.setKeepOnScreenCondition { container.model.settings.value == null }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        setContent { NorthstarRoot(container.model) }
        handle(intent)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** A notification tap carries the task to open (or none, for the planning nudge → Today). */
    private fun handle(intent: android.content.Intent?) {
        intent ?: return
        val model = (application as NorthstarApp).container.model
        // Share sheet: text (and a subject, if any) becomes a prefilled Quick Add.
        if (intent.action == android.content.Intent.ACTION_SEND) {
            val subject = intent.getStringExtra(android.content.Intent.EXTRA_SUBJECT)?.trim().orEmpty()
            val body = intent.getStringExtra(android.content.Intent.EXTRA_TEXT)?.trim().orEmpty()
            val text = listOf(subject, body).filter { it.isNotEmpty() }.distinct().joinToString(" ").replace(Regex("\\s+"), " ").take(500)
            model.requestQuickAdd(text)
            setIntent(android.content.Intent())
            return
        }
        val data = intent.data ?: return
        if (data.scheme != "northstar") return
        when (data.host) {
            "add" -> model.requestQuickAdd()
            "search" -> model.requestSearch()
            else -> model.requestOpen(intent.getStringExtra(EXTRA_TASK))
        }
        setIntent(android.content.Intent())
    }

    companion object { const val EXTRA_TASK = "taskId" }

    /**
     * The splash is drawn before the app can read settings, so Android 13+ lets us choose the splash theme
     * for the *next* launch: the palette's colours in the chosen mode ("System" follows the night qualifier).
     */
    private fun applySplashTheme(s: com.muthukumar.northstar.model.Settings) {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        val geist = s.palette == com.muthukumar.northstar.model.Palette.Geist
        val theme = when (s.theme) {
            com.muthukumar.northstar.model.ThemeChoice.Night -> if (geist) R.style.Theme_Northstar_Splash_GeistNight else R.style.Theme_Northstar_Splash_NorthstarNight
            com.muthukumar.northstar.model.ThemeChoice.Daylight -> if (geist) R.style.Theme_Northstar_Splash_GeistDay else R.style.Theme_Northstar_Splash_NorthstarDay
            com.muthukumar.northstar.model.ThemeChoice.System -> if (geist) R.style.Theme_Northstar_Splash_GeistAuto else R.style.Theme_Northstar_Splash_NorthstarAuto
        }
        runCatching { splashScreen.setSplashScreenTheme(theme) }
    }

    override fun onResume() {
        super.onResume()
        (application as NorthstarApp).container.model.refreshToday()
    }

    override fun onStop() {
        super.onStop()
        // Match the launcher icon to the palette once the user has left the app (see LauncherIcon).
        if (!isChangingConfigurations) (application as NorthstarApp).container.model.settings.value?.let {
            com.muthukumar.northstar.app.LauncherIcon.apply(this, it.palette)
            applySplashTheme(it)
        }
    }
}
