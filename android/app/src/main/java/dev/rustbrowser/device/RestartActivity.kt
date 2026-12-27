package dev.rustbrowser.device

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.util.Log
import dev.rustbrowser.MainActivity
import kotlin.concurrent.thread

/**
 * Ends every process of the app and starts it again.
 *
 * The engine can only start once in a process, so after it was lost, nothing less helps:
 * leaving the app and coming back would show the same process.
 */
class RestartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        others().forEach { Process.killProcess(it.pid) }
        // Android can forget to start a process whose predecessor is just ending, and would
        // then show nothing but the icon.
        val end = SystemClock.uptimeMillis() + PATIENCE
        while (others().isNotEmpty() && SystemClock.uptimeMillis() < end) SystemClock.sleep(50)
        open(applicationContext, Intent.FLAG_ACTIVITY_CLEAR_TASK)
        // Only once this method is over, Android goes on with the start.
        val app = applicationContext
        thread(name = "restart") { makeSure(app) }
    }

    /** Android 11 has been seen to forget it even so. This process stays until the browser is there. */
    private fun makeSure(app: Context) {
        repeat(ATTEMPTS) {
            val end = SystemClock.uptimeMillis() + PATIENCE
            while (SystemClock.uptimeMillis() < end) {
                if (others().any { it.processName == app.packageName }) Runtime.getRuntime().exit(0)
                SystemClock.sleep(50)
            }
            Log.w("RustBrowser", "Android has not started the browser, so it is asked again")
            open(app, 0)
        }
        Runtime.getRuntime().exit(0)
    }

    private fun open(app: Context, flags: Int) = app.startActivity(
        Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or flags),
    )

    /** Only ever lists processes of this app. */
    private fun others() = getSystemService(ActivityManager::class.java).runningAppProcesses.orEmpty()
        .filter { it.pid != Process.myPid() && it.uid == Process.myUid() }

    companion object {
        private const val PATIENCE = 3_000L
        private const val ATTEMPTS = 3

        fun restart(context: Context) = context.startActivity(
            Intent(context, RestartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
