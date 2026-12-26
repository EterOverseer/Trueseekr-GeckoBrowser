package com.example.media

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-memory ring buffer storing the last [MAX_ENTRIES] timestamped media diagnostics events.
 * Strictly privacy-safe: callers must never pass URLs, page titles, or cookies.
 */
object MediaEventLog {
    const val MAX_ENTRIES = 200
    private val lock = Any()
    private val entries = ArrayDeque<String>(MAX_ENTRIES)
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun record(
        tag: String,
        detail: String,
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        val safeTag = tag.replace("\n", " ").replace("\r", " ").take(24)
        val safeDetail = detail.replace("\n", " ").replace("\r", " ").take(220)
        synchronized(lock) {
            val formattedTime = timeFormat.format(Date(timestampMs))
            if (entries.size >= MAX_ENTRIES) {
                entries.removeFirst()
            }
            entries.addLast("$formattedTime | $safeTag | $safeDetail")
        }
    }

    fun snapshot(): List<String> = synchronized(lock) {
        entries.toList()
    }

    fun size(): Int = synchronized(lock) {
        entries.size
    }

    fun dump(): String = synchronized(lock) {
        if (entries.isEmpty()) "" else entries.joinToString(separator = "\n")
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
        }
    }
}
