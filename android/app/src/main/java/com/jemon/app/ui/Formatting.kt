package com.jemon.app.ui

/** `1:24` for under an hour, `1:02:30` otherwise. */
internal fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

internal fun formatRange(startMs: Long, endMs: Long): String =
    "${formatTime(startMs)} – ${formatTime(endMs)}"

internal fun formatScore(score: Double): String = "%.2f".format(score)

internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var size = bytes.toDouble()
    var unit = 0
    while (size >= 1024 && unit < units.lastIndex) {
        size /= 1024
        unit++
    }
    return if (unit == 0) "%d %s".format(bytes, units[0])
           else "%.1f %s".format(size, units[unit])
}

internal fun formatDuration(seconds: Double?): String {
    if (seconds == null) return "—"
    return formatTime((seconds * 1000).toLong())
}

/**
 * Trim an ISO-8601 timestamp down to the date portion (YYYY-MM-DD).
 * API-24 safe: no java.time, no DateTimeFormatter.
 */
internal fun formatCreatedAt(iso: String): String {
    if (iso.length >= 10 && iso[4] == '-' && iso[7] == '-') return iso.substring(0, 10)
    return iso
}
