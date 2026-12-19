package com.naina.assistant

/** App-screen language (Hindi / English). Separate from the language Naina listens and speaks in. */
object L {
    @Volatile
    var en = false

    fun t(hi: String, en: String): String = if (this.en) en else hi
}
