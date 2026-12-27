package dev.rustbrowser.device

import android.app.Activity
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.rustbrowser.BuildConfig
import dev.rustbrowser.R
import dev.rustbrowser.ffi.describeTombstone
import java.io.File
import kotlin.concurrent.thread

/**
 * Says why the browser could not start, instead of closing again. Lives in a process of its own
 * and is made of plain views, so that it opens whatever is wrong with the rest.
 */
class StartTroubleActivity : Activity() {
    private lateinit var report: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val space = (resources.displayMetrics.density * 24).toInt()
        fun text(size: Float, content: String) = TextView(this).apply {
            textSize = size
            text = content
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, space / 2)
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(space, space * 2, space, space * 2)
        }
        list.addView(text(24f, getString(R.string.start_failed)))
        list.addView(text(16f, getString(R.string.start_failed_hint)))
        list.addView(button(R.string.start_again) { startAgain() })
        list.addView(button(R.string.copy_error_report) { copy() })
        report = text(12f, summary()).apply { setTextIsSelectable(true) }
        list.addView(report)
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(list) })
        addStack()
    }

    private fun button(label: Int, action: (View) -> Unit) = Button(this).apply {
        setText(label)
        isAllCaps = false
        setOnClickListener(action)
    }

    private fun summary() = buildString {
        appendLine("Stark Browser ${BuildConfig.VERSION_NAME}, GeckoView ${BuildConfig.GECKOVIEW_VERSION}")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})")
        appendLine("${Build.DISPLAY}, ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine()
        StartGuard.exception(this@StartTroubleActivity)?.let(::appendLine)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            StartGuard.crash(this@StartTroubleActivity)?.let {
                appendLine("reason ${it.reason}, status ${it.status}: ${it.description.orEmpty()}")
            }
        }
    }

    /** Android's record of a crash in native code can only be read by native code, which may crash again. */
    private fun addStack() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val reading = File(filesDir, "reading-start-error")
        if (reading.exists()) return
        thread(name = "stack") {
            try {
                val crash = StartGuard.crash(this)?.takeIf { it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE } ?: return@thread
                val bytes = crash.traceInputStream?.use { it.readBytes() } ?: return@thread
                reading.createNewFile()
                val stack = describeTombstone(bytes)
                reading.delete()
                if (stack != null) runOnUiThread { report.append(stack) }
            } catch (error: Throwable) {
                // Also errors, such as a native library that does not fit the phone.
                Log.w("RustBrowser", "The stack of the crash cannot be read", error)
                runOnUiThread { report.append(error.toString()) }
            }
        }
    }

    private fun copy() = getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText(getString(R.string.start_failed), report.text))

    private fun startAgain() {
        StartGuard.forgive(this)
        Crashes.forget(this)
        File(filesDir, "reading-start-error").delete()
        RestartActivity.restart(this)
        finish()
    }

    companion object {
        fun show(context: Context) = context.startActivity(
            Intent(context, StartTroubleActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
    }
}
