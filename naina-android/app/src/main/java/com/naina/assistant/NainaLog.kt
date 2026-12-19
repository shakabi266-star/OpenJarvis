package com.naina.assistant

import android.os.Handler
import android.os.Looper

/**
 * In-memory conversation log. Lines starting with "आप: " are what the user said or typed,
 * "नैना: " are Naina's replies, anything else is a small system note. The chat screen draws it.
 */
object NainaLog {
    const val USER = "आप: "
    const val NAINA = "नैना: "

    private val lines = ArrayDeque<String>()
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    var listener: (() -> Unit)? = null

    fun add(s: String) {
        synchronized(lines) {
            lines.addLast(s)
            while (lines.size > 200) lines.removeFirst()
        }
        main.post { listener?.invoke() }
    }

    fun lines(): List<String> = synchronized(lines) { lines.toList() }

    fun clear() {
        synchronized(lines) { lines.clear() }
        main.post { listener?.invoke() }
    }

    fun text(): String = synchronized(lines) { lines.joinToString("\n") }
}
