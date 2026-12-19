package com.naina.assistant

import org.json.JSONObject

/**
 * Understands the everyday commands OFFLINE, in Hindi and English, with no API.
 * Anything it cannot understand returns null and (if an API key is set) goes to the AI instead.
 */
object CommandParser {

    class Result(
        val say: String,
        val actions: List<JSONObject>,
        /** If true, `say` contains "%s" which is replaced by the result of the (first) action. */
        val speakResult: Boolean = false,
        val cancel: Boolean = false
    )

    private fun act(type: String, vararg kv: Pair<String, Any>): JSONObject {
        val o = JSONObject().put("type", type)
        kv.forEach { (k, v) -> o.put(k, v) }
        return o
    }

    private fun one(say: String, a: JSONObject) = Result(say, listOf(a))

    // ------------------------------------------------------------------ helpers

    fun norm(s: String): String =
        s.lowercase()
            .replace("\u093C", "") // nukta: ज़ -> ज, फ़ -> फ
            .replace("ँ", "ं")
            .replace(Regex("[^\\p{L}\\p{M}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun has(t: String, vararg words: String) = words.any { t.contains(it) }

    private fun tokens(t: String) = t.split(' ').filter { it.isNotEmpty() }

    private val fillers = setOf(
        "को", "का", "की", "के", "से", "पर", "में", "ज़रा", "जरा", "प्लीज", "please", "plz", "नैना", "naina",
        "अब", "फिर", "तुम", "आप", "मेरे", "मेरा", "मेरी", "the", "a", "my", "to", "for", "me", "ऐप", "app",
        "एप", "एप्प", "application", "अप्लिकेशन", "एप्लीकेशन"
    )

    private val actionWords = setOf(
        "खोलो", "खोल", "खोलिए", "खोलें", "दो", "दीजिए", "करो", "कर", "करना", "कीजिए", "लगाओ", "लगा", "लगाइए",
        "चालू", "शुरू", "चलाओ", "चला", "open", "launch", "start", "run", "ओपन", "call", "कॉल", "कोल",
        "फोन", "फ़ोन", "phone", "dial", "जाओ", "जा", "ऑन", "on", "off", "ऑफ", "बंद", "बन्द", "भेजो", "भेज",
        "सर्च", "search", "ढूंढो", "ढूंढ", "खोजो", "खोज", "बताओ", "बता", "सुनाओ", "दिखाओ", "दिखा", "हाँ", "हां"
    )

    private fun strip(t: String, extra: Set<String> = emptySet()): String =
        tokens(t).filter { it !in fillers && it !in actionWords && it !in extra }.joinToString(" ")

    private val digitWords = mapOf(
        "शून्य" to '0', "ज़ीरो" to '0', "जीरो" to '0', "zero" to '0',
        "एक" to '1', "one" to '1', "दो" to '2', "two" to '2', "तीन" to '3', "three" to '3',
        "चार" to '4', "four" to '4', "पांच" to '5', "पाँच" to '5', "पाच" to '5', "five" to '5',
        "छह" to '6', "छः" to '6', "छे" to '6', "छै" to '6', "six" to '6',
        "सात" to '7', "seven" to '7', "आठ" to '8', "eight" to '8', "नौ" to '9', "nine" to '9'
    )

    /** "नौ आठ सात ..." or "98765" -> "98765" ; null if the text is not a phone number. */
    private fun spokenNumber(s: String): String? {
        val sb = StringBuilder()
        for (tk in tokens(s)) {
            when {
                tk.all { it.isDigit() } -> sb.append(tk)
                digitWords.containsKey(tk) -> sb.append(digitWords[tk])
                else -> return null
            }
        }
        return if (sb.length >= 5) sb.toString() else null
    }

    private val hourWords = mapOf(
        "एक" to 1, "one" to 1, "दो" to 2, "two" to 2, "तीन" to 3, "three" to 3, "चार" to 4, "four" to 4,
        "पांच" to 5, "पाँच" to 5, "five" to 5, "छह" to 6, "छः" to 6, "छे" to 6, "six" to 6, "सात" to 7, "seven" to 7,
        "आठ" to 8, "eight" to 8, "नौ" to 9, "nine" to 9, "दस" to 10, "ten" to 10, "ग्यारह" to 11, "eleven" to 11,
        "बारह" to 12, "twelve" to 12
    )

    private val minuteWords = mapOf(
        "पांच" to 5, "पाँच" to 5, "दस" to 10, "पंद्रह" to 15, "पन्द्रह" to 15, "बीस" to 20, "पच्चीस" to 25,
        "तीस" to 30, "पैंतीस" to 35, "चालीस" to 40, "पैंतालीस" to 45, "पचास" to 50, "पचपन" to 55,
        "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty five" to 45
    )

    private fun firstNumber(t: String): Int? {
        Regex("\\d+").find(t)?.let { return it.value.toInt() }
        for (tk in tokens(t)) {
            hourWords[tk]?.let { return it }
            minuteWords[tk]?.let { return it }
        }
        return null
    }

    // ------------------------------------------------------------------ app names

    /** Hindi/Hinglish spoken name -> installed-app label(s), alternatives separated by '|'. */
    private val apps: List<Pair<List<String>, String>> = listOf(
        listOf("व्हाट्सएप", "व्हाट्सऐप", "वॉट्सऐप", "वाट्सएप", "व्हाट्स ऐप", "व्हाट्स एप", "whatsapp", "whats app") to "WhatsApp",
        listOf("यूट्यूब", "यू ट्यूब", "youtube", "you tube") to "YouTube",
        listOf("क्रोम", "chrome", "ब्राउज़र", "ब्राउजर", "browser", "इंटरनेट") to "Chrome|Browser|Internet",
        listOf("कैमरा", "कैमरे", "camera") to "Camera",
        listOf("गैलरी", "गेलरी", "gallery", "फोटो", "फ़ोटो", "photos") to "Gallery|Photos",
        listOf("इंस्टाग्राम", "इंस्टा", "instagram", "insta") to "Instagram",
        listOf("फेसबुक", "facebook") to "Facebook",
        listOf("गूगल", "google") to "Google",
        listOf("मैप्स", "मैप", "नक्शा", "maps", "map") to "Maps",
        listOf("प्ले स्टोर", "प्लेस्टोर", "play store", "playstore") to "Play Store",
        listOf("डायलर", "dialer", "फोन ऐप") to "Phone|Dialer",
        listOf("मैसेज", "मैसेजेस", "messages", "message", "एसएमएस", "sms") to "Messages|Messaging",
        listOf("कैलकुलेटर", "कैलक्युलेटर", "calculator") to "Calculator",
        listOf("घड़ी", "घडी", "क्लॉक", "clock") to "Clock",
        listOf("कॉन्टैक्ट", "कांटेक्ट", "संपर्क", "contacts", "contact") to "Contacts",
        listOf("म्यूजिक", "संगीत", "गाने", "music") to "Music",
        listOf("स्नैपचैट", "snapchat") to "Snapchat",
        listOf("टेलीग्राम", "telegram") to "Telegram",
        listOf("ट्विटर", "twitter") to "X|Twitter",
        listOf("जीमेल", "gmail") to "Gmail",
        listOf("ईमेल", "email", "मेल") to "Gmail|Email",
        listOf("पेटीएम", "paytm") to "Paytm",
        listOf("फोनपे", "फोन पे", "phonepe") to "PhonePe",
        listOf("जीपे", "गूगल पे", "gpay", "google pay") to "Google Pay|GPay",
        listOf("अमेज़न", "अमेजन", "amazon") to "Amazon",
        listOf("फ्लिपकार्ट", "flipkart") to "Flipkart",
        listOf("नेटफ्लिक्स", "netflix") to "Netflix",
        listOf("स्पॉटिफाई", "spotify") to "Spotify",
        listOf("फाइल", "फाइल्स", "files", "file manager") to "Files|File Manager",
        listOf("कैलेंडर", "कैलेण्डर", "calendar") to "Calendar",
        listOf("नोट्स", "नोट", "notes") to "Notes|Keep",
        listOf("टॉर्च ऐप", "torch app") to "Flashlight"
    )

    private fun lev(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[b.length]
    }

    /**
     * @param fuzzy also accept a name that the recogniser heard slightly wrong
     *              (e.g. "क्रूम" for "क्रोम"). Only used after "खोलो/open".
     */
    private fun appLabel(spoken: String, fuzzy: Boolean = false): String? {
        val s = spoken.trim()
        if (s.isEmpty()) return null
        // longest alias first so "गूगल पे" beats "गूगल"
        var best: Pair<Int, String>? = null
        for ((aliases, label) in apps) {
            for (a in aliases) {
                val na = norm(a)
                if (s == na || s.contains(na)) {
                    if (best == null || na.length > best.first) best = Pair(na.length, label)
                }
            }
        }
        if (best != null) return best.second
        if (!fuzzy) return null

        // closest known name, trying the whole phrase and each single word
        val candidates = listOf(s) + tokens(s)
        var bestDist = Int.MAX_VALUE
        var bestLabel: String? = null
        for (c in candidates) {
            if (c.length < 3) continue
            for ((aliases, label) in apps) {
                for (a in aliases) {
                    val na = norm(a)
                    if (na.length < 3) continue
                    val dist = lev(c, na)
                    val limit = maxOf(1, minOf(c.length, na.length) / 4)
                    if (dist <= limit && dist < bestDist) {
                        bestDist = dist
                        bestLabel = label
                    }
                }
            }
        }
        return bestLabel
    }

    // ------------------------------------------------------------------ main entry

    fun parse(raw: String): Result? {
        val t = SpeechFix.apply(raw)
        if (t.isEmpty()) return null
        val words = tokens(t)

        // --- stop / cancel
        if (words.size <= 3 && has(t, "रुको", "रुक जा", "रूको", "चुप", "बस करो", "stop", "cancel", "रहने दो", "छोड़ो", "छोडो")) {
            return Result("ठीक है", emptyList(), cancel = true)
        }

        // --- small talk (no phone action)
        if (has(t, "कैसी हो", "कैसे हो", "how are you")) return Result("मैं ठीक हूँ, आप बताइए", emptyList())
        if (has(t, "तुम्हारा नाम", "तेरा नाम", "आपका नाम", "your name", "कौन हो")) return Result("मेरा नाम नैना है", emptyList())
        if (has(t, "धन्यवाद", "शुक्रिया", "thank")) return Result("कोई बात नहीं", emptyList())

        // --- time / battery
        if (has(t, "कितने बजे", "क्या समय", "समय क्या", "टाइम क्या", "what time", "time kya", "बैटरी कितनी", "बैटरी कितना", "battery") &&
            !has(t, "सेटिंग")
        ) {
            return Result("%s", listOf(act("device_info")), speakResult = true)
        }

        // --- flashlight
        if (has(t, "टॉर्च", "टार्च", "torch", "फ्लैश", "फ़्लैश", "flash", "टोर्च")) {
            val off = has(t, "बंद", "बन्द", "ऑफ", "off", "band")
            return one(if (off) "टॉर्च बंद" else "टॉर्च चालू", act("flashlight", "on" to !off))
        }

        // --- volume
        if (has(t, "आवाज", "वॉल्यूम", "वोल्यूम", "volume", "साउंड", "sound")) {
            return when {
                has(t, "म्यूट", "mute", "साइलेंट", "silent", "बंद") ->
                    one("आवाज़ बंद", act("volume", "direction" to "mute"))
                has(t, "बढ़", "बढ", "ज्यादा", "ज़्यादा", "तेज", "up", "increase", "high", "फुल") ->
                    one("आवाज़ बढ़ा दी", act("volume", "direction" to "up"))
                has(t, "कम", "घटा", "धीमा", "धीरे", "down", "decrease", "low") ->
                    one("आवाज़ कम कर दी", act("volume", "direction" to "down"))
                else -> null
            }
        }

        // --- navigation (only for short phrases so normal sentences are not hijacked)
        if (words.size <= 4) {
            when {
                has(t, "वापस", "पीछे", "back") -> return one("ठीक है", act("back"))
                has(t, "होम", "home", "घर") -> return one("ठीक है", act("home"))
                has(t, "रिसेंट", "recent", "सारे ऐप", "सभी ऐप") -> return one("ठीक है", act("recents"))
                has(t, "नोटिफिकेशन", "notification", "सूचना") -> return one("ठीक है", act("notifications"))
                has(t, "क्विक सेटिंग", "quick settings") -> return one("ठीक है", act("quick_settings"))
                has(t, "स्क्रीनशॉट", "स्क्रीन शॉट", "screenshot") -> return one("स्क्रीनशॉट ले रही हूँ", act("screenshot"))
                has(t, "लॉक", "lock", "स्क्रीन बंद") -> return one("ठीक है", act("lock_screen"))
                has(t, "एंटर", "enter") -> return one("ठीक है", act("press_enter"))
            }
        }

        // --- scroll
        if (has(t, "स्क्रॉल", "scroll", "नीचे जाओ", "ऊपर जाओ", "नीचे करो", "ऊपर करो")) {
            val dir = when {
                has(t, "ऊपर", "up") -> "up"
                has(t, "बाएं", "बायें", "left") -> "left"
                has(t, "दाएं", "दायें", "right") -> "right"
                else -> "down"
            }
            return one("ठीक है", act("scroll", "direction" to dir))
        }

        // --- alarm / timer
        if (has(t, "टाइमर", "timer")) {
            val n = firstNumber(t) ?: return null
            val secs = if (has(t, "सेकंड", "second")) n else n * 60
            return one("$n ${if (has(t, "सेकंड", "second")) "सेकंड" else "मिनट"} का टाइमर लगा दिया", act("set_timer", "seconds" to secs, "label" to "Naina"))
        }
        if (has(t, "अलार्म", "alarm", "जगा", "उठा")) {
            var h = firstNumber(t) ?: return null
            if (h > 24) return null
            var m = 0
            when {
                has(t, "साढ़े", "साढे", "साड़े", "half past") -> m = 30
                has(t, "सवा", "quarter past") -> m = 15
                has(t, "पौने", "quarter to") -> {
                    m = 45
                    h -= 1
                }
            }
            if (has(t, "शाम", "रात", "दोपहर", "pm", "evening", "night", "afternoon") && h in 1..11) h += 12
            if (has(t, "रात") && h == 12) h = 0
            if (h < 0) h = 23
            val hh = h % 24
            return one(
                "अलार्म %02d:%02d पर लगा दिया".format(hh, m),
                act("set_alarm", "hour" to hh, "minute" to m, "label" to "Naina")
            )
        }

        // --- call
        if (has(t, "फोन लगा", "फोन कर", "कॉल", "कोल कर", "कोल लगा", "call", "dial", "फोन मिला", "बात करा", "बात कर")) {
            val target = strip(t, setOf("बात", "करा", "करवा", "मिला", "मिलाओ", "लगवा", "लगवाओ"))
            if (target.isEmpty()) return Result("किसे फ़ोन करना है?", emptyList())
            val num = spokenNumber(target)
            val to = num ?: target
            return one("$to को फ़ोन लगा रही हूँ", act("call", "to" to to))
        }

        // --- sms
        if (has(t, "मैसेज", "message", "sms", "एसएमएस", "टेक्स्ट")) {
            val m = Regex("^(.+?) (?:को|ko) .*?(?:कि|कि|की|that|बोलो|बोल दो|लिखो|लिख दो) (.+)$").find(t)
            if (m != null) {
                val who = strip(m.groupValues[1])
                val body = m.groupValues[2].trim()
                if (who.isNotEmpty() && body.isNotEmpty()) {
                    return one("$who को मैसेज भेज दिया", act("sms", "to" to (spokenNumber(who) ?: who), "text" to body))
                }
            }
        }

        // --- settings pages
        if (has(t, "वाईफाई", "वाई फाई", "वाइफाई", "wifi", "wi fi", "वाई-फाई")) {
            return one("वाई-फ़ाई सेटिंग खोल रही हूँ", act("open_settings", "page" to "wifi"))
        }
        if (has(t, "ब्लूटूथ", "ब्लू टूथ", "bluetooth")) {
            return one("ब्लूटूथ सेटिंग खोल रही हूँ", act("open_settings", "page" to "bluetooth"))
        }
        if (has(t, "लोकेशन", "location", "जीपीएस", "gps")) {
            return one("लोकेशन सेटिंग खोल रही हूँ", act("open_settings", "page" to "location"))
        }
        if (has(t, "डिस्प्ले", "display", "ब्राइटनेस", "brightness")) {
            return one("डिस्प्ले सेटिंग खोल रही हूँ", act("open_settings", "page" to "display"))
        }
        if (has(t, "बैटरी सेटिंग", "battery settings", "बैटरी यूसेज")) {
            return one("बैटरी सेटिंग खोल रही हूँ", act("open_settings", "page" to "battery"))
        }
        if (has(t, "सेटिंग", "settings") && has(t, "खोल", "open", "ओपन", "चालू", "दिखा")) {
            return one("सेटिंग खोल रही हूँ", act("open_settings", "page" to "main"))
        }

        // --- web search
        if (has(t, "सर्च", "search", "ढूंढ", "ढूँढ", "खोजो", "खोज", "गूगल पर", "google पर")) {
            val q = strip(t, setOf("गूगल", "google", "इंटरनेट", "नेट", "web", "वेब"))
            if (q.isNotEmpty()) return one("$q खोज रही हूँ", act("search_web", "query" to q))
        }

        // --- click / type on screen
        if (has(t, "दबाओ", "दबा", "क्लिक", "click", "टैप", "tap", "press")) {
            val what = strip(t, setOf("दबाओ", "दबा", "क्लिक", "click", "टैप", "tap", "press", "बटन", "button"))
            if (what.isNotEmpty()) return one("ठीक है", act("click_text", "text" to what))
        }
        if (has(t, "लिखो", "टाइप", "type", "लिख दो", "write")) {
            val what = t.replace(Regex("^.*?(लिखो|लिख दो|टाइप करो|टाइप|type|write)\\s*"), "").trim()
            if (what.isNotEmpty()) return one("ठीक है", act("type", "text" to what))
        }

        // --- open an app (keep this LAST, "खोल" is a very common word)
        if (has(t, "खोल", "ओपन", "open", "चालू", "शुरू", "चला", "launch", "start", "लगाओ")) {
            val name = strip(t)
            if (name.isNotEmpty()) {
                val label = appLabel(name, fuzzy = true)
                if (label != null) return one("ठीक है", act("open_app", "name" to label))
                // Latin-script name that is not in our list: try it as spoken
                if (name.all { it.code < 128 || it == ' ' }) return one("ठीक है", act("open_app", "name" to name))
            }
        }
        // just the app's name, e.g. "यूट्यूब"
        if (words.size <= 2) {
            val label = appLabel(t)
            if (label != null) return one("ठीक है", act("open_app", "name" to label))
        }

        return null
    }
}
