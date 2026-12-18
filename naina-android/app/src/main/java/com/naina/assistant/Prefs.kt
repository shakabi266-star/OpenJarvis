package com.naina.assistant

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("naina", Context.MODE_PRIVATE)

    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) { sp.edit().putString("apiKey", v.trim()).apply() }

    var model: String
        get() = sp.getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(v) { sp.edit().putString("model", v.trim().ifEmpty { DEFAULT_MODEL }).apply() }

    /** BCP-47 tag used for speech recognition and TTS, e.g. hi-IN or en-IN. */
    var language: String
        get() = sp.getString("language", "hi-IN") ?: "hi-IN"
        set(v) { sp.edit().putString("language", v).apply() }

    /** true = always listening for the word "Naina"; false = only when the user taps the mic. */
    var wakeWord: Boolean
        get() = sp.getBoolean("wakeWord", true)
        set(v) { sp.edit().putBoolean("wakeWord", v).apply() }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
    }
}
