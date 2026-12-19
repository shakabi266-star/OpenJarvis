package com.naina.assistant

import org.json.JSONArray
import org.json.JSONObject

/** Observe screen -> ask Gemini -> run actions -> repeat, until the model says it is done. */
class Agent(
    private val brain: Brain,
    private val phone: PhoneController,
    /** Returns a screenshot (JPEG, base64) when "screen vision" is on, otherwise null. */
    private val screenshot: () -> String? = { null }
) {
    private val history = ArrayList<JSONObject>()

    @Volatile
    var cancelled = false

    fun run(command: String, say: (String) -> Unit) {
        cancelled = false
        addUser("User said: $command\n\nCurrent screen:\n${phone.screenText()}")
        trim()

        for (step in 1..MAX_STEPS) {
            if (cancelled) {
                say("ठीक है, रोक दिया")
                return
            }
            val reply = try {
                brain.ask(history)
            } catch (e: Exception) {
                NainaLog.add("गड़बड़: ${e.message}")
                if (history.isNotEmpty() && history.last().optString("role") == "user") {
                    history.removeAt(history.lastIndex)
                }
                say(friendly(e))
                return
            }
            history.add(Brain.msg("model", reply.toString()))

            val spoken = reply.optString("say", "")
            if (spoken.isNotBlank()) say(spoken)

            val actions = reply.optJSONArray("actions") ?: JSONArray()
            val results = StringBuilder()
            for (i in 0 until actions.length()) {
                if (cancelled) break
                val act = actions.optJSONObject(i) ?: continue
                val r = phone.execute(act)
                NainaLog.add("• ${act.optString("type")}: $r")
                results.append(act.optString("type")).append(": ").append(r).append('\n')
            }

            val done = reply.optBoolean("done", actions.length() == 0)
            if (done || cancelled) {
                trim()
                return
            }
            Thread.sleep(900)
            addUser("Action results:\n$results\nCurrent screen:\n${phone.screenText()}")
        }
        say("यह काम पूरा नहीं हो पाया, एक बार फिर बता दीजिए")
    }

    /** Adds a user turn; the newest one carries a screenshot, older screenshots are dropped to save data. */
    private fun addUser(text: String) {
        val shot = try {
            screenshot()
        } catch (_: Exception) {
            null
        }
        for (h in history) {
            val parts = h.optJSONArray("parts") ?: continue
            while (parts.length() > 1) parts.remove(parts.length() - 1)
        }
        history.add(if (shot != null) Brain.msgWithImage("user", text, shot) else Brain.msg("user", text))
    }

    private fun trim() {
        while (history.size > 10) history.removeAt(0)
        while (history.isNotEmpty() && history[0].optString("role") != "user") history.removeAt(0)
    }

    private fun friendly(e: Exception): String {
        val m = e.message ?: ""
        return when {
            m.contains("नहीं डाली") -> "पहले ऐप में API key डालिए"
            m.contains("Unable to resolve host") || m.contains("UnknownHost") || m.contains("timeout", true) ->
                "इंटरनेट नहीं चल रहा"
            m.contains("API error 401") || m.contains("API error 403") -> "API key ग़लत है या चालू नहीं है"
            m.contains("API error 404") -> "मॉडल का नाम ग़लत है"
            m.contains("API error 400") -> "API ने रिक्वेस्ट मना कर दी, मॉडल का नाम जाँचिए"
            m.contains("API error 429") -> "AI की लिमिट पूरी हो गई, थोड़ी देर बाद कोशिश कीजिए"
            else -> "AI से जवाब नहीं मिला"
        }
    }

    companion object {
        const val MAX_STEPS = 10
    }
}
