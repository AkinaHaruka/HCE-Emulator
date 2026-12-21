package com.akinachan.ecard.diagnostics

import com.akinachan.ecard.iso7816.hex
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Pure-JVM formatter for complete HCE APDU interaction logs. */
object ApduLogFormatter {
    private fun formatTime(timestamp: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.CHINA).format(Date(timestamp))

    private fun statusWord(response: ByteArray): String =
        if (response.size >= 2) {
            "SW=" + response.copyOfRange(response.size - 2, response.size).hex()
        } else {
            "SW=INVALID"
        }

    private fun deactivationReason(reason: Int): String = when (reason) {
        0 -> "LINK_LOSS"
        1 -> "DESELECTED"
        else -> "CODE_$reason"
    }

    fun exportHeader(exportedAt: Long): String =
        "=== eCard HCE APDU Debug Log · Exported ${formatTime(exportedAt)} ===\n\n"

    fun formatExchange(
        timestamp: Long,
        session: Long,
        sequence: Long,
        command: ByteArray,
        response: ByteArray,
        durationMs: Long,
        note: String? = null
    ): String {
        val header = buildString {
            append("[${formatTime(timestamp)}] ")
            append("Session #$session · #$sequence · ${durationMs}ms · ${statusWord(response)}")
            if (!note.isNullOrBlank()) append(" · $note")
        }
        val cmdHex = command.hex().ifEmpty { "<EMPTY>" }
        val rspHex = response.hex().ifEmpty { "<EMPTY>" }
        return "$header\n  CMD (${command.size}B): $cmdHex\n  RSP (${response.size}B): $rspHex\n"
    }

    fun formatFailure(
        timestamp: Long,
        session: Long,
        sequence: Long,
        command: ByteArray,
        durationMs: Long,
        reason: String
    ): String {
        val cmdHex = command.hex().ifEmpty { "<EMPTY>" }
        return "[${formatTime(timestamp)}] Session #$session · #$sequence · ${durationMs}ms · ERR: $reason\n" +
            "  CMD (${command.size}B): $cmdHex\n"
    }

    fun formatDeactivated(timestamp: Long, session: Long, reason: Int): String =
        "[${formatTime(timestamp)}] Session #$session · DEACTIVATED (${deactivationReason(reason)})\n"
}
