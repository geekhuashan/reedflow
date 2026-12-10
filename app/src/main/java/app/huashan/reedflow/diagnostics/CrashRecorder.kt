package app.huashan.reedflow.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import app.huashan.reedflow.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Keeps a short, on-device record of why ReedFlow last closed unexpectedly, so a crash the user
 * reports can be traced. Nothing leaves the device: the user copies the report from Settings → About.
 *
 * - Uncaught Java/Kotlin exceptions are written to a small file before the process dies.
 * - On Android 11+, the system's own exit records add native crashes, ANRs and low-memory kills,
 *   which no in-process handler can catch.
 */
object CrashRecorder {
    private const val DIR = "diagnostics"
    private const val FILE = "crashes.txt"
    private const val CLEARED_AT_FILE = "cleared_at"
    private const val MAX_FILE_CHARS = 96 * 1024
    private const val MAX_STACK_CHARS = 12 * 1024
    internal const val ENTRY_SEPARATOR = "\n=====\n"

    data class Report(val count: Int, val lastAtMs: Long?, val text: String)

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(appContext, thread.name, error) }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    private fun dir(context: Context) = File(context.filesDir, DIR)

    private fun record(context: Context, threadName: String, error: Throwable) {
        val entry = formatEntry(
            timeMs = System.currentTimeMillis(),
            version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            threadName = threadName,
            stack = Log.getStackTraceString(error).take(MAX_STACK_CHARS)
        )
        val d = dir(context).apply { mkdirs() }
        val f = File(d, FILE)
        val existing = if (f.isFile) f.readText() else ""
        f.writeText(appendTrimmed(existing, entry, MAX_FILE_CHARS))
    }

    internal fun formatEntry(timeMs: Long, version: String, threadName: String, stack: String): String =
        "Crash at ${formatTime(timeMs)} · v$version · thread $threadName\n$stack".trimEnd()

    /** Appends [entry], dropping the oldest entries until the text fits in [maxChars]. */
    internal fun appendTrimmed(existing: String, entry: String, maxChars: Int): String {
        val entries = existing.split(ENTRY_SEPARATOR).filter { it.isNotBlank() }.toMutableList()
        entries += entry
        while (entries.size > 1 && entries.joinToString(ENTRY_SEPARATOR).length > maxChars) {
            entries.removeAt(0)
        }
        return entries.joinToString(ENTRY_SEPARATOR).take(maxChars)
    }

    internal fun countEntries(text: String): Int =
        text.split(ENTRY_SEPARATOR).count { it.isNotBlank() }

    private fun formatTime(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))

    fun clear(context: Context) {
        val d = dir(context).apply { mkdirs() }
        File(d, FILE).delete()
        File(d, CLEARED_AT_FILE).writeText(System.currentTimeMillis().toString())
    }

    /** Reads the recorded crashes plus the system's abnormal-exit records. Call off the main thread. */
    fun report(context: Context): Report {
        val d = dir(context)
        val f = File(d, FILE)
        val javaText = if (f.isFile) f.readText() else ""
        val clearedAt = File(d, CLEARED_AT_FILE).takeIf { it.isFile }
            ?.readText()?.trim()?.toLongOrNull() ?: 0L
        val exits = systemExits(context, clearedAt)
        val javaCount = countEntries(javaText)
        // A Java crash shows up both in our file and in the system records; count it once.
        val systemCrashes = exits.count { it.reason == ApplicationExitInfo.REASON_CRASH }
        val count = maxOf(javaCount, systemCrashes) + exits.count { it.reason != ApplicationExitInfo.REASON_CRASH }
        val lastAt = listOfNotNull(
            exits.maxOfOrNull { it.timestamp },
            if (javaCount > 0 && f.isFile) f.lastModified() else null
        ).maxOrNull()
        if (count == 0) return Report(0, null, "")
        val text = buildString {
            append("ReedFlow ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n")
            if (exits.isNotEmpty()) {
                append("\nSystem exit records (newest first):\n")
                exits.forEach { append(describeExit(it)).append('\n') }
            }
            if (javaText.isNotBlank()) {
                append("\nRecorded crashes (oldest first):\n")
                append(javaText).append('\n')
            }
        }
        return Report(count, lastAt, text)
    }

    private fun systemExits(context: Context, sinceMs: Long): List<ApplicationExitInfo> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val am = context.getSystemService(ActivityManager::class.java) ?: return emptyList()
        val abnormal = setOf(
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_LOW_MEMORY,
            ApplicationExitInfo.REASON_SIGNALED,
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE
        )
        return runCatching { am.getHistoricalProcessExitReasons(context.packageName, 0, 12) }
            .getOrDefault(emptyList())
            .filter { it.reason in abnormal && it.timestamp > sinceMs }
    }

    private fun describeExit(info: ApplicationExitInfo): String {
        val reason = when (info.reason) {
            ApplicationExitInfo.REASON_CRASH -> "crash (Java/Kotlin)"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
            ApplicationExitInfo.REASON_ANR -> "not responding (ANR)"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "killed for low memory"
            ApplicationExitInfo.REASON_SIGNALED -> "killed by signal ${info.status}"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "killed for excessive resource use"
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "failed to start"
            else -> "reason ${info.reason}"
        }
        val importance = if (info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) "foreground" else "background"
        return buildString {
            append("- ${formatTime(info.timestamp)} · $reason · $importance · pss ${info.pss / 1024} MB · rss ${info.rss / 1024} MB")
            info.description?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it.take(200)) }
            if (info.reason == ApplicationExitInfo.REASON_ANR) {
                val trace = runCatching {
                    info.traceInputStream?.bufferedReader()?.use { r -> r.lineSequence().take(60).joinToString("\n") }
                }.getOrNull()
                if (!trace.isNullOrBlank()) append("\n").append(trace)
            }
        }
    }
}
