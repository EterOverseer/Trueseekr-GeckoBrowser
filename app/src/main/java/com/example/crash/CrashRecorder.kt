package com.example.crash

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Records uncaught exceptions to app-private storage (excluded from backup)
 * without capturing URLs, page titles, or cookies.
 */
object CrashRecorder {
    private const val TAG = "CrashRecorder"
    const val CRASH_DIR_NAME = "crash_logs"
    private const val PENDING_FILE_NAME = "pending_crash.txt"
    private const val LAST_FILE_NAME = "last_crash.txt"
    private const val MAX_TRACE_CHARS = 16_000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        val appContext = context.applicationContext ?: context
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                recordCrash(
                    context = appContext,
                    threadName = thread.name,
                    throwable = throwable,
                )
            }.onFailure { err ->
                Log.e(TAG, "Failed to record crash report", err)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
        installed = true
    }

    internal fun buildReport(
        threadName: String,
        throwable: Throwable,
        appVersionName: String = BuildConfig.VERSION_NAME,
        appVersionCode: Int = BuildConfig.VERSION_CODE,
        androidRelease: String = Build.VERSION.RELEASE ?: "unknown",
        androidSdkInt: Int = Build.VERSION.SDK_INT,
        deviceManufacturer: String = Build.MANUFACTURER ?: "unknown",
        deviceModel: String = Build.MODEL ?: "unknown",
        timestampMs: Long = System.currentTimeMillis(),
        mediaEventLog: String = com.example.media.MediaEventLog.dump(),
    ): String {
        val dateText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US)
            .format(Date(timestampMs))
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val rawTrace = sw.toString()
        val trace = if (rawTrace.length > MAX_TRACE_CHARS) {
            rawTrace.take(MAX_TRACE_CHARS) + "\n... (truncated)"
        } else {
            rawTrace
        }
        return buildString {
            appendLine("Time: $dateText")
            appendLine("App Version: $appVersionName ($appVersionCode)")
            appendLine("Android: $androidRelease (API $androidSdkInt)")
            appendLine("Device: $deviceManufacturer $deviceModel")
            appendLine("Thread: $threadName")
            appendLine()
            append(trace.trimEnd())
            if (mediaEventLog.isNotBlank()) {
                appendLine()
                appendLine()
                appendLine("--- Media Event Log ---")
                append(mediaEventLog.trimEnd())
            }
        }
    }

    internal fun recordCrashToDir(
        dir: File,
        report: String,
    ) {
        if (!dir.exists()) {
            dir.mkdirs()
        }
        File(dir, PENDING_FILE_NAME).writeText(report, Charsets.UTF_8)
        File(dir, LAST_FILE_NAME).writeText(report, Charsets.UTF_8)
    }

    fun recordCrash(
        context: Context,
        threadName: String,
        throwable: Throwable,
    ) {
        val report = buildReport(
            threadName = threadName,
            throwable = throwable,
        )
        recordCrashToDir(crashDir(context), report)
    }

    fun readPendingCrash(context: Context): String? =
        readTextIfExists(File(crashDir(context), PENDING_FILE_NAME))

    fun clearPendingCrash(context: Context) {
        runCatching {
            val file = File(crashDir(context), PENDING_FILE_NAME)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun readLastCrash(context: Context): String? =
        readTextIfExists(File(crashDir(context), LAST_FILE_NAME))

    private fun crashDir(context: Context): File =
        File(context.filesDir, CRASH_DIR_NAME)

    private fun readTextIfExists(file: File): String? = runCatching {
        if (file.exists() && file.isFile) {
            file.readText(Charsets.UTF_8).takeIf { it.isNotBlank() }
        } else {
            null
        }
    }.getOrNull()
}
