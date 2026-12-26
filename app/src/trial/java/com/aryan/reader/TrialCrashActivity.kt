package com.aryan.reader

import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import kotlin.system.exitProcess

private const val REPORT = "trial-crash.txt"

/** Shows testers why the app stopped, in its own process so that it works when the app does not. */
class TrialCrashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = runCatching { File(filesDir, REPORT).readText() }.getOrDefault("No details were saved.")
        val pad = (20 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(pad, pad * 2, pad, pad)
        }
        column.addView(TextView(this).apply {
            text = "Episteme Writing stopped. Your notes are still saved. Please copy these details, or take a screenshot, and send them."
            textSize = 17f
        })
        column.addView(Button(this).apply {
            text = "Copy details"
            setOnClickListener {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Episteme Writing", report))
                text = "Copied"
            }
        })
        column.addView(TextView(this).apply {
            text = report
            textSize = 12f
            setTextIsSelectable(true)
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }
}

/** Installs the handler before the application starts. */
class TrialCrashInstaller : ContentProvider() {
    override fun onCreate(): Boolean {
        val app = context?.applicationContext ?: context ?: return true
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val shown = runCatching { save(app, "${about()}\nThread ${thread.name}\n${error.stackTraceToString()}"); show(app) }.isSuccess
            if (!shown) system?.uncaughtException(thread, error)
            Process.killProcess(Process.myPid())
            exitProcess(10)
        }
        if (Build.VERSION.SDK_INT >= 30) runCatching { reportNativeCrash(app) }
        return true
    }

    /** Crashes inside native code cannot be caught, so they are shown on the next start. */
    @androidx.annotation.RequiresApi(30)
    private fun reportNativeCrash(app: Context) {
        val last = app.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(app.packageName, 0, 5)
            .firstOrNull { it.processName == app.packageName } ?: return
        val seen = app.getSharedPreferences("trial-crash", Context.MODE_PRIVATE)
        if (last.reason != ApplicationExitInfo.REASON_CRASH_NATIVE || seen.getLong("at", 0L) == last.timestamp) return
        seen.edit().putLong("at", last.timestamp).commit()
        val trace = last.traceInputStream?.use { String(it.readBytes(), Charsets.ISO_8859_1) }.orEmpty()
        val words = Regex("[\\x20-\\x7E]{5,}").findAll(trace).map { it.value }.take(260).joinToString("\n")
        save(app, "${about()}\nNative crash: ${last.description} status ${last.status}\n$words")
        show(app)
    }

    private fun about() = "${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}"
    private fun save(app: Context, text: String) = File(app.filesDir, REPORT).writeText(text.take(60_000))
    private fun show(app: Context) =
        app.startActivity(Intent(app, TrialCrashActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
