package com.naina.assistant

import android.os.Handler
import android.os.Looper

/** Tiny in-memory log so the main screen can show what Naina heard, said and did. */
object NainaLog {
    private val lines = ArrayDeque<String>()
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    var listener: (() -> Unit)? = null

    fun add(s: String) {
        synchronized(lines) {
            lines.addLast(s)
            while (lines.size > 40) lines.removeFirst()
        }
        main.post { listener?.invoke() }
    }

    fun text(): String = synchronized(lines) { lines.joinToString("\n") }
}
