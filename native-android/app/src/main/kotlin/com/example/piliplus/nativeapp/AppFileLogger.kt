package com.example.piliplus.nativeapp

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Optional application/player diagnostics.
 *
 * Android 10+ uses MediaStore Downloads so the file is created at
 * Download/PiliPlus-Miuix_logs without broad storage permission. Android 8/9
 * uses the public Downloads directory and requires WRITE_EXTERNAL_STORAGE.
 */
object AppFileLogger {
    private const val TAG = "PiliPlusFileLog"
    private const val PREFS = "native_logging"
    private const val PREF_ENABLED = "enabled"
    private const val DIRECTORY = "PiliPlus-Miuix_logs"

    private val lock = Any()
    @Volatile private var enabled = false
    private var appContext: Context? = null
    private var output: OutputStream? = null
    private var mediaUri: Uri? = null
    private var exceptionHandlerInstalled = false
    private var previousExceptionHandler: Thread.UncaughtExceptionHandler? = null

    fun initialize(context: Context) {
        synchronized(lock) {
            appContext = context.applicationContext
            if (!exceptionHandlerInstalled) {
                previousExceptionHandler = Thread.getDefaultUncaughtExceptionHandler()
                Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                    log("FATAL", "UncaughtException", "thread=${thread.name}\n${stackTrace(error)}")
                    previousExceptionHandler?.uncaughtException(thread, error)
                }
                exceptionHandlerInstalled = true
            }
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(PREF_ENABLED, false)) {
            if (!enable(context)) {
                prefs.edit().putBoolean(PREF_ENABLED, false).apply()
                Log.e(TAG, "Could not restore file logging; permission or Downloads storage is unavailable")
            }
        }
        log("INFO", "Application", "PiliPlus Native started")
    }

    fun isEnabled(): Boolean = enabled

    fun enable(context: Context): Boolean = synchronized(lock) {
        if (enabled && output != null) return true
        appContext = context.applicationContext
        return try {
            closeOutputLocked()
            val name = "PiliPlus-Miuix-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.log"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/$DIRECTORY",
                    )
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.applicationContext.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("MediaStore could not create the Downloads log")
                val stream = resolver.openOutputStream(uri, "w")
                    ?: error("MediaStore could not open the Downloads log")
                mediaUri = uri
                output = stream
                // Make the file visible immediately. The stream remains writable.
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                    null,
                    null,
                )
            } else {
                val downloads = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS,
                )
                val directory = File(downloads, DIRECTORY)
                if (!directory.exists() && !directory.mkdirs()) {
                    error("Could not create ${directory.absolutePath}")
                }
                output = FileOutputStream(File(directory, name), true)
                mediaUri = null
            }
            enabled = true
            writeLocked("INFO", "Logger", "Logging enabled. Destination: Download/$DIRECTORY")
            true
        } catch (error: Throwable) {
            enabled = false
            closeOutputLocked()
            Log.e(TAG, "Failed to enable file logging", error)
            false
        }
    }

    fun disable(context: Context? = null) {
        synchronized(lock) {
            if (enabled) writeLocked("INFO", "Logger", "Logging disabled")
            enabled = false
            closeOutputLocked()
            (context?.applicationContext ?: appContext)?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                ?.edit()?.putBoolean(PREF_ENABLED, false)?.apply()
        }
    }

    fun log(level: String, tag: String, message: String) {
        if (!enabled) return
        synchronized(lock) {
            if (enabled) writeLocked(level, tag, message)
        }
    }

    private fun writeLocked(level: String, tag: String, message: String) {
        val stream = output ?: return
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val safe = redact(message)
        try {
            stream.write("[$time] [$level] [$tag] $safe\n".toByteArray(StandardCharsets.UTF_8))
            stream.flush()
        } catch (error: Throwable) {
            enabled = false
            Log.e(TAG, "Log write failed", error)
            closeOutputLocked()
        }
    }

    private fun closeOutputLocked() {
        runCatching { output?.flush() }
        runCatching { output?.close() }
        output = null
        mediaUri = null
    }

    private fun redact(value: String): String =
        value
            .replace(Regex("(?i)(cookie|authorization|access_key|refresh_token|token)\\s*[:=]\\s*[^\\s,;]+"), "$1=<redacted>")
            .replace(Regex("https?://[^\\s?]+\\?[^\\s]+"), "<signed-media-url-redacted>")

    private fun stackTrace(error: Throwable): String =
        android.util.Log.getStackTraceString(error)

    private const val unused = 0
}
