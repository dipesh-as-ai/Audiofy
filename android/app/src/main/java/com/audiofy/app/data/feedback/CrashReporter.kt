package com.audiofy.app.data.feedback

import android.content.Context
import com.audiofy.app.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Keeps the last crash on the device so the next launch can *ask* whether to send it.
 * Nothing leaves the phone unless the user taps Send.
 */
object CrashReporter {
    private const val FILE_NAME = "last_crash.txt"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file(appContext).writeText(format(thread.name, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun pending(context: Context): String? =
        file(context).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        file(context).delete()
    }

    fun format(threadName: String, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return "Audiofy ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) on thread $threadName\n$trace".take(20_000)
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)
}
