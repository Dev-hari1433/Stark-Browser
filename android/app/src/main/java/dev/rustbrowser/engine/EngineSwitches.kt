package dev.rustbrowser.engine

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Switches that the engine reads before anything else, so that they can only come from a file.
 *
 * The engine turns scripts into machine code while they run. In the process of the browser
 * itself, only small scripts of its own run, which do not need that. But a mistake there ends
 * the whole browser, and at the start there were some. Pages keep it in their own processes.
 */
object EngineSwitches {
    private const val CONTENT = "prefs:\n  javascript.options.main_process_disable_jit: true\n"

    /** Null if there is no such file. The engine then starts with its usual switches. */
    fun file(context: Context): String? {
        // The engine's reader of such files does not work on older versions.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val file = File(context.filesDir, "engine-switches.yaml")
        return try {
            if (!file.exists() || file.readText() != CONTENT) file.writeText(CONTENT)
            file.path
        } catch (error: java.io.IOException) {
            Log.w("RustBrowser", "The engine starts without its switches", error)
            null
        }
    }
}
