package com.islandx.app.feature.common

import android.content.Context
import android.content.Intent
import android.os.Build
import com.islandx.app.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Zero-network local crash recorder writing uncaught exceptions to app-private storage
 * so users on GitHub or other devices can share diagnostic stack traces manually.
 */
object LocalCrashLogger {
    private const val CRASH_FILE_NAME = "last_crash.txt"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeCrashReport(appContext, thread, throwable)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, throwable)
        }
        installed = true
    }

    private fun writeCrashReport(context: Context, thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
        val report = buildString {
            appendLine("=== IslandX Local Crash Report ===")
            appendLine("Time: $timestamp")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT}, Android ${Build.VERSION.RELEASE})")
            appendLine("Thread: ${thread.name}")
            appendLine("--- Stack Trace ---")
            appendLine(sw.toString().take(12_000))
        }
        File(context.filesDir, CRASH_FILE_NAME).writeText(report)
    }

    fun hasCrashReport(context: Context): Boolean {
        val file = File(context.filesDir, CRASH_FILE_NAME)
        return file.exists() && file.length() > 0L
    }

    fun readCrashReport(context: Context): String? {
        return try {
            val file = File(context.filesDir, CRASH_FILE_NAME)
            if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
        } catch (_: Throwable) {
            null
        }
    }

    fun clearCrashReport(context: Context) {
        try {
            File(context.filesDir, CRASH_FILE_NAME).delete()
        } catch (_: Throwable) {
        }
    }

    fun shareCrashReport(context: Context): Boolean {
        val report = readCrashReport(context) ?: return false
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "IslandX Crash Log (${Build.MODEL})")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Crash Log")
        return AppLaunchHelper.safeStartActivity(context, chooser)
    }
}
