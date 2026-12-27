package dev.rustbrowser.device

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.File

/**
 * Keeps a browser that cannot start from closing without a word. What ends the app in its first
 * seconds is shown by [StartTroubleActivity], at once or when the icon is tapped the next time.
 *
 * Nothing in here may need Rust, the engine or Compose: any of them can be what fails.
 */
class StartGuard(private val app: Application) {
    // Android gives an application its folders only after it was created.
    private val mark by lazy { File(app.filesDir, MARK) }

    @Volatile
    private var isStarting = false

    /** Call this before anything else. Returns whether the last start ended in a crash. */
    fun begin(): Boolean {
        val failed = mark.exists() && (error(app).exists() || crash(app) != null)
        if (failed) return true
        retry()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            if (isStarting) show(error) else before?.uncaughtException(thread, error)
        }
        return false
    }

    /** From now on, a crash belongs to this start and not to the last one. */
    private fun retry() {
        isStarting = true
        attempt {
            error(app).delete()
            mark.writeText(System.currentTimeMillis().toString())
        }
    }

    /** The start went well, or the app has left the screen, where Android may end it. */
    fun over() {
        if (!isStarting) return
        isStarting = false
        attempt { mark.delete() }
    }

    private fun show(error: Throwable) {
        Log.e(TAG, "The start has failed", error)
        attempt {
            error(app).writeText(error.stackTraceToString().take(MAX_TEXT))
            StartTroubleActivity.show(app)
        }
        Process.killProcess(Process.myPid())
    }

    companion object {
        private const val TAG = "RustBrowser"
        private const val MARK = "starting"
        private const val MAX_TEXT = 16_000
        private const val MAX_EXITS = 16

        private fun error(context: Context) = File(context.filesDir, "start-error")

        /** What nobody caught in the last start. */
        fun exception(context: Context): String? = try {
            error(context).takeIf { it.exists() }?.readText()
        } catch (problem: java.io.IOException) {
            null
        }

        /** Lets the next start happen as if there had been no trouble. */
        fun forgive(context: Context) = attempt {
            error(context).delete()
            File(context.filesDir, MARK).delete()
        }

        /** How the browser itself, and not a page, ended since its last start, if that was no wish of anybody. */
        fun crash(context: Context): ApplicationExitInfo? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
            return try {
                val since = File(context.filesDir, MARK).takeIf { it.exists() }?.readText()?.toLongOrNull() ?: return null
                context.getSystemService(ActivityManager::class.java)
                    .getHistoricalProcessExitReasons(null, 0, MAX_EXITS)
                    .firstOrNull { it.processName == context.packageName && it.timestamp >= since }
                    ?.takeIf { it.reason in failures }
            } catch (problem: Exception) {
                Log.w(TAG, "Could not ask how the last start ended", problem)
                null
            }
        }

        /** Some phone makers end apps with a signal, or for reasons of their own. */
        private val failures = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) emptySet() else setOf(
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE, ApplicationExitInfo.REASON_SIGNALED,
            ApplicationExitInfo.REASON_EXIT_SELF, ApplicationExitInfo.REASON_OTHER,
        )

        private fun attempt(action: () -> Unit) {
            try {
                action()
            } catch (problem: Exception) {
                // No room left, for example. The browser can start without this.
                Log.w(TAG, "The start cannot be watched", problem)
            }
        }
    }
}
