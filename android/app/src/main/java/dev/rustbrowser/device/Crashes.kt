package dev.rustbrowser.device

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import dev.rustbrowser.ffi.CrashReport
import dev.rustbrowser.ffi.describeTombstone
import dev.rustbrowser.ffi.recordCrash
import java.io.File

/**
 * Writes reports about crashes that Rust cannot notice itself. Rust removes addresses and
 * other personal things from them. They stay on the device unless the user shares them.
 */
class Crashes(private val context: Context, private val directory: File) {
    private val seen = context.getSharedPreferences("crashes", Context.MODE_PRIVATE)

    /** Notices exceptions that nobody caught, before they end the app. */
    fun watch() {
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(ANDROID, error.toString(), error.stackTraceToString())
            system?.uncaughtException(thread, error)
        }
    }

    /**
     * Asks Android how processes of the app ended before. Crashes in native code leave no
     * other trace. That includes those of single pages, which the app survives.
     */
    fun collect() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            val last = seen.getLong(COLLECTED, 0)
            val exits = context.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(null, 0, MAX_EXITS)
                .filter { it.timestamp > last }
            for (exit in exits.asReversed()) {
                val source = when (exit.reason) {
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> NATIVE
                    ApplicationExitInfo.REASON_ANR -> FROZEN
                    else -> continue
                }
                val process = exit.processName.substringAfter(':', "main")
                record(source, "process $process: ${exit.description.orEmpty()}", trace(exit))
            }
            exits.maxOfOrNull { it.timestamp }?.let { seen.edit().putLong(COLLECTED, it).apply() }
        } catch (error: Exception) {
            Log.w(TAG, "Could not ask how the app ended before", error)
        }
    }

    /** The stack of the crash. Android keeps it from version 12, and for freezes from 11. */
    private fun trace(exit: ApplicationExitInfo): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return ""
        val bytes = try {
            exit.traceInputStream?.use { stream ->
                val buffer = java.io.ByteArrayOutputStream()
                val part = ByteArray(8192)
                while (buffer.size() < MAX_TRACE) {
                    val length = stream.read(part)
                    if (length < 0) break
                    buffer.write(part, 0, length)
                }
                buffer.toByteArray()
            }
        } catch (error: java.io.IOException) {
            null
        } ?: return "Android kept no stack"
        return if (exit.reason == ApplicationExitInfo.REASON_ANR) {
            // What the main thread was waiting for comes first.
            bytes.decodeToString().substringAfter("\"main\"", "").lines().take(MAX_LINES).joinToString("\n")
        } else {
            describeTombstone(bytes) ?: "Android's report could not be read"
        }
    }

    /**
     * Whether to tell the user about a crash. Crashed pages were already on screen, and what
     * the browser survived was mentioned when it happened.
     */
    fun isNews(reports: List<CrashReport>): Boolean =
        reports.any { it.atMillis > seen.getLong(OFFERED, 0) && endedTheApp(it) }

    private fun endedTheApp(report: CrashReport) = when (report.source) {
        ANDROID -> true
        // Other processes belong to pages.
        NATIVE, FROZEN -> report.summary.startsWith("process main")
        else -> false
    }

    fun markSeen(reports: List<CrashReport>) {
        val latest = reports.maxOfOrNull { it.atMillis } ?: return
        seen.edit().putLong(OFFERED, latest).apply()
    }

    private fun record(source: String, summary: String, details: String) {
        try {
            recordCrash(directory.path, source, summary, details)
        } catch (problem: Throwable) {
            // Whatever is wrong here must not hide the original error.
            Log.e(TAG, "Could not write a crash report", problem)
        }
    }

    companion object {
        private const val TAG = "RustBrowser"
        private const val ANDROID = "android"
        private const val NATIVE = "native"
        private const val FROZEN = "not responding"
        private const val COLLECTED = "collected"
        private const val OFFERED = "offered"
        private const val MAX_EXITS = 16
        private const val MAX_TRACE = 4 * 1024 * 1024
        private const val MAX_LINES = 40

        /** The user has just read what went wrong, and need not hear of it again. Waits for the disk. */
        fun forget(context: Context) {
            val now = System.currentTimeMillis()
            context.getSharedPreferences("crashes", Context.MODE_PRIVATE).edit()
                .putLong(COLLECTED, now).putLong(OFFERED, now).commit()
        }
    }
}
