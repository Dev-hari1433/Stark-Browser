package dev.rustbrowser

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.app.ActivityCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import dev.rustbrowser.device.DownloadNotices
import dev.rustbrowser.device.StartTroubleActivity
import dev.rustbrowser.device.VideoWindow
import dev.rustbrowser.engine.BrowserEngine
import dev.rustbrowser.engine.MediaAction
import dev.rustbrowser.engine.MediaCommand
import dev.rustbrowser.ffi.Theme
import dev.rustbrowser.ui.BrowserScreen
import dev.rustbrowser.ui.BrowserTheme
import dev.rustbrowser.ui.LocalFavicons
import dev.rustbrowser.ui.Screen
import dev.rustbrowser.ui.collectOnMainThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val engine: BrowserEngine
        get() = (application as BrowserApplication).engine
    private val videoWindow by lazy { VideoWindow(this) { engine.control(MediaCommand.Fill(it)) } }

    /** When the app last opened something over itself. */
    private var asked = -OWN_START

    /** Tells this one from others that Android made before or since. */
    private var number = 0

    /** Hears of questions for permissions, which no method of an activity is called for. */
    private val permissions = object : ActivityCompat.PermissionCompatDelegate {
        override fun requestPermissions(activity: Activity, permissions: Array<String>, requestCode: Int): Boolean {
            asked = SystemClock.uptimeMillis()
            return false
        }

        @Deprecated("In Android, too")
        override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) = false
    }

    /** What a notification leads to, until it is shown. */
    private val wanted = MutableStateFlow<Screen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val start = installSplashScreen()
        super.onCreate(savedInstanceState)
        if ((application as BrowserApplication).hasTrouble) {
            StartTroubleActivity.show(this)
            finish()
            return
        }
        // The first thing to see is already in the user's colors.
        start.setKeepOnScreenCondition { engine.settings.value == null && engine.failure.value == null }
        enableEdgeToEdge()
        ActivityCompat.setPermissionCompatDelegate(permissions)
        number = ++latest
        beFluent()
        (application as BrowserApplication).media
        lifecycleScope.launch {
            combine(engine.settings, engine.fullScreen, engine.playback) { settings, fullScreen, playback ->
                videoWindow.update(
                    allowed = settings?.pictureInPicture != false,
                    // Someone who wants quiet as soon as the app is left would not expect a window.
                    allowedInPage = settings?.pictureInPicture != false && settings?.backgroundPlayback != false,
                    fullScreen, playback,
                )
            }.collect()
        }
        window.decorView.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            videoWindow.onLayout(right - left, bottom - top)
        }
        // When recreated, the link was already opened the first time.
        if (savedInstanceState == null) receive(intent)
        setContent {
            val settings by engine.settings.collectOnMainThread()
            val theme = settings?.theme ?: Theme.DARK
            LaunchedEffect(settings?.theme) { settings?.theme?.let(::rememberForStart) }
            BrowserTheme(theme, dynamic = settings?.dynamicColors == true) {
                CompositionLocalProvider(LocalFavicons provides engine.icons) { BrowserScreen(engine, videoWindow.small, wanted, videoWindow::open) }
            }
        }
    }

    /** Many phones show an app only 60 pictures a second if it does not ask for what the screen can do. */
    private fun beFluent() {
        @Suppress("DEPRECATION") // Its replacement starts with Android 11.
        val screen = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay) ?: return
        val now = screen.mode
        val fastest = screen.supportedModes
            .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
            .maxOfOrNull { it.refreshRate } ?: return
        try {
            window.attributes = window.attributes.apply { preferredRefreshRate = fastest }
        } catch (error: RuntimeException) {
            // Phone makers change how this works. Pages are fine without it.
            Log.w("RustBrowser", "The screen stays at its own speed", error)
        }
    }

    override fun onDestroy() {
        // Not if another one has taken over already.
        if (number == latest) ActivityCompat.setPermissionCompatDelegate(null)
        super.onDestroy()
    }

    /** Android draws the next start screen before the app can say anything. */
    private fun rememberForStart(theme: Theme) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        splashScreen.setSplashScreenTheme(
            when (theme) {
                Theme.DARK, Theme.AMOLED -> R.style.Theme_RustBrowser_Start
                Theme.LIGHT -> R.style.Theme_RustBrowser_Start_Light
                Theme.SYSTEM -> R.style.Theme_RustBrowser_Start_LikeSystem
            },
        )
    }

    /** The home button, but not when another app comes up by itself. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android says the same when the app itself asks for a file or a permission.
        if (SystemClock.uptimeMillis() - asked > OWN_START) videoWindow.onLeaving()
    }

    @Deprecated("Called by everything that starts another activity")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        asked = SystemClock.uptimeMillis()
        @Suppress("DEPRECATION")
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        videoWindow.onChanged(isInPictureInPictureMode)
        // Closing the window stops the video, while making it large again does not.
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            engine.control(MediaCommand.Do(MediaAction.PAUSE))
        }
    }

    override fun onStart() {
        super.onStart()
        engine.send { setVisible(true) }
        videoWindow.whyNot()?.let { engine.showMessage(getString(it)) }
    }

    override fun onStop() {
        engine.send { setVisible(false) }
        (application as BrowserApplication).start.over()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    /** Other apps can send anything to an exported activity. */
    private fun receive(intent: Intent) {
        if (engine.onIntent(intent)) return
        if (intent.action == DownloadNotices.SHOW_LIST) {
            wanted.value = Screen.DOWNLOADS
            return
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val link = intent.data ?: return
                if (link.scheme?.lowercase() in listOf("http", "https")) openTab(link.toString())
            }
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                // Apps like to put the title of a page before its address. Text without
                // an address is searched for.
                val shared = ADDRESS.find(text)?.value ?: text.take(MAX_SEARCH)
                if (shared.isNotEmpty()) openTab(shared)
            }
        }
    }

    private fun openTab(text: String) = engine.send {
        val private = engine.state.value.activeTab?.private == true
        // Going back leads to the tab before, but private and normal ones stay apart.
        if (private) openInTab(text, private = false, background = false) else openLink(text, background = false)
    }

    private companion object {
        val ADDRESS = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
        const val MAX_SEARCH = 500
        const val OWN_START = 1_000L
        var latest = 0
    }
}
