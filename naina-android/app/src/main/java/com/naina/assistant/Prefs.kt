package com.naina.assistant

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("naina", Context.MODE_PRIVATE)

    /** "groq" (free, very fast) or "gemini". Only used for things the offline commands cannot do. */
    var provider: String
        get() = sp.getString("provider", "groq") ?: "groq"
        set(v) { sp.edit().putString("provider", v).apply() }

    var apiKey: String
        get() = sp.getString("key_$provider", "") ?: ""
        set(v) { sp.edit().putString("key_$provider", v.trim()).apply() }

    var model: String
        get() = sp.getString("model_$provider", defaultModel(provider)) ?: defaultModel(provider)
        set(v) { sp.edit().putString("model_$provider", v.trim().ifEmpty { defaultModel(provider) }).apply() }

    /** BCP-47 tag used for speech recognition model and TTS, e.g. hi-IN or en-IN. */
    var language: String
        get() = sp.getString("language", "hi-IN") ?: "hi-IN"
        set(v) { sp.edit().putString("language", v).apply() }

    /** true = react only after hearing "Naina"; false = treat everything heard as a command. */
    var wakeWord: Boolean
        get() = sp.getBoolean("wakeWord", true)
        set(v) { sp.edit().putBoolean("wakeWord", v).apply() }

    /** true = the AI also gets a screenshot at every step (needs Accessibility + an online AI key). */
    var screenVision: Boolean
        get() = sp.getBoolean("screenVision", false)
        set(v) { sp.edit().putBoolean("screenVision", v).apply() }

    /** true = listen with the big offline model (if installed). */
    var bigModel: Boolean
        get() = sp.getBoolean("bigModel", true)
        set(v) { sp.edit().putBoolean("bigModel", v).apply() }

    /** Set while the big model is loading; still set at next start = the phone ran out of memory. */
    var bigLoading: Boolean
        get() = sp.getBoolean("bigLoading", false)
        set(v) { sp.edit().putBoolean("bigLoading", v).apply() }

    /** Language of the app screens ("hi" or "en"); separate from the speaking/listening language. */
    var uiLang: String
        get() = sp.getString("uiLang", "hi") ?: "hi"
        set(v) { sp.edit().putString("uiLang", v).apply() }

    /** Groq key used for Whisper hearing (kept separately so it works even when Gemini is the chat AI). */
    var groqKey: String
        get() = sp.getString("key_groq", "") ?: ""
        set(v) { sp.edit().putString("key_groq", v.trim()).apply() }

    /** true = while awake, each sentence is re-heard by Whisper online (much more accurate). */
    var cloudHearing: Boolean
        get() = sp.getBoolean("cloudHearing", true)
        set(v) { sp.edit().putBoolean("cloudHearing", v).apply() }

    /** Where the floating logo was left (screen pixels); -1 = not moved yet. */
    var bubbleX: Int
        get() = sp.getInt("bubbleX", -1)
        set(v) { sp.edit().putInt("bubbleX", v).apply() }

    var bubbleY: Int
        get() = sp.getInt("bubbleY", -1)
        set(v) { sp.edit().putInt("bubbleY", v).apply() }

    companion object {
        fun defaultModel(provider: String) =
            if (provider == "gemini") "gemini-2.5-flash" else "llama-3.3-70b-versatile"

        fun keyHelp(provider: String) =
            if (provider == "gemini") "aistudio.google.com" else "console.groq.com/keys"
    }
}
