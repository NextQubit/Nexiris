package com.nextqubit.nexiris.util

import android.content.Context
import android.os.Build
import com.nextqubit.nexiris.BuildConfigInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A small error log kept only on this phone (app-private storage), so a problem can be shared
 * by you, from Settings, if you choose. Entries hold the error and where it happened in
 * Nexiris's code; never screen text, captions or names.
 */
class CrashLog(context: Context) {
    private val appContext = context.applicationContext
    private val file = File(appContext.filesDir, "logs/errors.txt")

    /** Records an error that Nexiris caught and survived. */
    fun caught(where: String, t: Throwable) = append("Caught in $where", t)

    /** Records a crash (from the uncaught-exception handler), just before the app closes. */
    fun crashed(t: Throwable) = append("CRASH", t)

    @Synchronized
    private fun append(kind: String, t: Throwable) {
        runCatching {
            file.parentFile?.mkdirs()
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val entry = "--- $stamp · $kind\n${trace(t)}\n"
            val old = if (file.exists()) file.readText() else ""
            file.writeText((old + entry).takeLast(MAX_CHARS))
        }
    }

    @Synchronized
    fun entries(): Int = runCatching {
        if (file.exists()) file.readLines().count { it.startsWith("--- ") } else 0
    }.getOrDefault(0)

    @Synchronized
    fun clear() {
        file.delete()
    }

    /** The text you see, and share if you choose. */
    @Synchronized
    fun report(): String = buildString {
        appendLine("Nexiris crash report")
        appendLine("App ${BuildConfigInfo.versionName(appContext)} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine()
        val log = runCatching { if (file.exists()) file.readText() else "" }.getOrDefault("")
        append(log.ifBlank { "No errors recorded." })
    }

    /** Sends any crash to this log first, then lets Android close the app as usual. */
    fun installHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, t ->
            crashed(t)
            previous?.uncaughtException(thread, t)
        }
    }

    companion object {
        private const val MAX_CHARS = 48_000
        private const val MAX_FRAMES = 12

        /** Exception type, message and the first few lines of where it happened. */
        fun trace(t: Throwable): String = buildString {
            var e: Throwable? = t
            var depth = 0
            while (e != null && depth < 3) {
                if (depth > 0) append("Caused by: ")
                appendLine("${e.javaClass.name}: ${e.message?.take(200).orEmpty()}")
                e.stackTrace.take(MAX_FRAMES).forEach { appendLine("    at $it") }
                e = e.cause?.takeIf { it !== e }
                depth++
            }
        }.trimEnd()
    }
}
