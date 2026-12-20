package com.naina.assistant

import android.content.Context

/**
 * Runs one command: the offline parser first, the AI (API) only if the parser does not know it.
 * Used both for spoken commands (NainaService) and for typed ones (the chat box).
 * Blocking: call from a background thread.
 */
class Assistant(ctx: Context, private val prefs: Prefs) {
    private val phone = PhoneController(ctx.applicationContext)
    private val agent = Agent(Brain(prefs), phone) {
        if (prefs.screenVision) NainaAccessibilityService.instance?.screenshotBase64() else null
    }

    fun cancel() {
        agent.cancelled = true
    }

    fun run(cmd: String, speak: (String) -> Unit) {
        agent.cancelled = false
        val local = CommandParser.parse(cmd)
        when {
            local != null -> runLocal(local, speak)
            else -> {
                val chat = Chitchat.reply(cmd, prefs.language.startsWith("hi"))
                when {
                    chat != null -> speak(chat)
                    prefs.apiKey.isNotBlank() -> agent.run(cmd, speak)
                    else -> speak("यह मुझे समझ नहीं आया। ऐप में API key डालेंगे तो मैं और काम कर पाऊँगी।")
                }
            }
        }
    }

    private fun runLocal(r: CommandParser.Result, speak: (String) -> Unit) {
        if (r.cancel) {
            speak(r.say)
            return
        }
        var firstResult = ""
        var failed: String? = null
        for ((i, a) in r.actions.withIndex()) {
            val res = phone.execute(a)
            NainaLog.add("• ${a.optString("type")}: $res")
            if (i == 0) firstResult = res
            if (!res.startsWith("ok") && !r.speakResult && failed == null) failed = res
            if (i < r.actions.size - 1) Thread.sleep(700)
        }
        val say = when {
            failed != null -> failureText(failed)
            r.speakResult -> r.say.replace("%s", firstResult.removePrefix("ok").trim())
            else -> r.say
        }
        speak(say)
    }

    private fun failureText(res: String): String = when {
        res.contains("Accessibility") -> "पहले Naina ऐप में Accessibility चालू कीजिए"
        res.contains("अनुमति") -> res
        res.contains("app not found") -> "यह ऐप मुझे फ़ोन में नहीं मिला"
        res.contains("contact not found") -> "यह नाम contacts में नहीं मिला"
        res.contains("not found") -> "स्क्रीन पर यह नहीं दिखा"
        else -> "यह काम नहीं हो पाया"
    }
}
