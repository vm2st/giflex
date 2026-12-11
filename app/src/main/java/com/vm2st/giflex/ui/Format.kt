package com.vm2st.giflex.ui

import java.util.Locale

fun formatClock(ms: Long): String {
    val total = ms.coerceAtLeast(0)
    val h = total / 3_600_000
    val m = (total / 60_000) % 60
    val s = (total / 1000) % 60
    val milli = total % 1000
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d.%03d", h, m, s, milli)
    } else {
        String.format(Locale.US, "%02d:%02d.%03d", m, s, milli)
    }
}

fun formatDuration(ms: Long): String {
    val total = ms.coerceAtLeast(0)
    val h = total / 3_600_000
    val m = (total / 60_000) % 60
    val s = (total / 1000) % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun formatSeconds(ms: Long): String {
    val total = ms.coerceAtLeast(0)
    val s = total / 1000.0
    return if (s >= 10) String.format(Locale.US, "%.0f с", s)
    else String.format(Locale.US, "%.1f с", s)
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes Б"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.0f КБ", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f МБ", mb)
    return String.format(Locale.US, "%.2f ГБ", mb / 1024.0)
}
