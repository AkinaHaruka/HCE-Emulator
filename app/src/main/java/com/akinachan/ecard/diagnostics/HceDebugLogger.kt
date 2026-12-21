package com.akinachan.ecard.diagnostics

import android.content.Context
import com.akinachan.ecard.data.AppPreferences
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** Local file logger for complete HCE interaction traces. Never sends system notifications. */
object HceDebugLogger {
    private const val MAX_LOG_BYTES = 2 * 1024 * 1024L
    private const val KEEP_LOG_BYTES = 1024 * 1024

    private val executor = Executors.newSingleThreadExecutor()
    private val sequence = AtomicLong(0)
    private val fileLock = Any()

    private fun logFile(context: Context) =
        File(context.applicationContext.noBackupFilesDir, "hce-apdu-debug.log")

    fun logExchange(
        context: Context,
        session: Long,
        receivedAt: Long,
        command: ByteArray,
        response: ByteArray,
        durationMs: Long,
        note: String? = null
    ) {
        if (!AppPreferences.isDebugLogEnabled(context)) return
        val app = context.applicationContext
        val cmdCopy = command.copyOf()
        val rspCopy = response.copyOf()
        val seq = sequence.incrementAndGet()
        executor.execute {
            if (!AppPreferences.isDebugLogEnabled(app)) return@execute
            append(app, ApduLogFormatter.formatExchange(receivedAt, session, seq, cmdCopy, rspCopy, durationMs, note))
        }
    }

    fun logFailure(
        context: Context,
        session: Long,
        receivedAt: Long,
        command: ByteArray,
        durationMs: Long,
        reason: String
    ) {
        if (!AppPreferences.isDebugLogEnabled(context)) return
        val app = context.applicationContext
        val cmdCopy = command.copyOf()
        val seq = sequence.incrementAndGet()
        executor.execute {
            if (!AppPreferences.isDebugLogEnabled(app)) return@execute
            append(app, ApduLogFormatter.formatFailure(receivedAt, session, seq, cmdCopy, durationMs, reason))
        }
    }

    fun logDeactivated(context: Context, session: Long, reason: Int) {
        if (!AppPreferences.isDebugLogEnabled(context)) return
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        executor.execute {
            if (!AppPreferences.isDebugLogEnabled(app)) return@execute
            append(app, ApduLogFormatter.formatDeactivated(now, session, reason))
        }
    }

    fun readLog(context: Context): String {
        val file = logFile(context)
        return synchronized(fileLock) {
            if (!file.exists()) "" else runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        }
    }

    fun clear(context: Context) {
        val app = context.applicationContext
        val file = logFile(app)
        sequence.set(0)
        synchronized(fileLock) {
            if (file.exists()) file.delete()
        }
        AppPreferences.markLogUpdated(app)
    }

    fun exportText(context: Context): String =
        ApduLogFormatter.exportHeader(System.currentTimeMillis()) + readLog(context)

    private fun append(context: Context, entry: String) {
        val file = logFile(context)
        runCatching {
            synchronized(fileLock) {
                file.parentFile?.mkdirs()
                file.appendText(entry, Charsets.UTF_8)
                trimIfNeeded(file)
            }
            AppPreferences.markLogUpdated(context)
        }
    }

    private fun trimIfNeeded(file: File) {
        if (!file.exists() || file.length() <= MAX_LOG_BYTES) return
        val bytes = file.readBytes()
        if (bytes.size <= KEEP_LOG_BYTES) return
        var start = bytes.size - KEEP_LOG_BYTES
        while (start < bytes.size && bytes[start] != '\n'.code.toByte()) {
            start++
        }
        if (start < bytes.size) start++
        file.writeBytes(bytes.copyOfRange(start, bytes.size))
    }
}
