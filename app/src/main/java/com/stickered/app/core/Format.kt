package com.stickered.app.core

import java.util.Locale

fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "0 KB"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun formatKb(bytes: Long): String = "${(bytes / 1024.0).let { if (it < 10) String.format(Locale.US, "%.1f", it) else it.toInt().toString() }} KB"

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000.0)
    return String.format(Locale.US, "%.1fs", totalSeconds)
}

fun formatTimecode(ms: Long): String {
    val seconds = (ms / 1000).toInt()
    val millis = ((ms % 1000) / 100).toInt()
    return String.format(Locale.US, "%d.%01ds", seconds, millis)
}

/** WhatsApp only accepts [a-zA-Z0-9_.- ] in identifiers, and forbids "..". */
fun sanitizeIdentifier(raw: String): String {
    val cleaned = raw.trim()
        .replace(Regex("[^A-Za-z0-9_.\\- ]"), "")
        .replace(Regex("\\.{2,}"), ".")
        .take(128)
    return cleaned.ifBlank { "pack_${System.currentTimeMillis()}" }
}

fun sanitizePackName(raw: String): String = raw.replace(Regex("[\\p{Cntrl}]"), "").trim().take(MAX_TEXT_CHARS_FOR_NAME)

private const val MAX_TEXT_CHARS_FOR_NAME = 128

fun percentageOf(part: Long, whole: Long): Float =
    if (whole <= 0L) 0f else (part.toFloat() / whole.toFloat()).coerceIn(0f, 1f)
