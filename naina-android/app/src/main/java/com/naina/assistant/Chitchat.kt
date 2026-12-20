package com.naina.assistant

import java.util.Calendar
import kotlin.random.Random

/**
 * Offline small talk and little helpers (greetings, jokes, date, calculator, coin...). No internet, no API.
 * It does NOT think: it recognises many everyday phrases and answers from a built-in script.
 * Returns null when it does not know the sentence, so the caller can ask the AI instead.
 */
object Chitchat {

    private class Intent(
        val keys: List<String>,
        val maxWords: Int,
        val hi: List<String>,
        val en: List<String>
    )

    private fun n(s: String) = " " + CommandParser.norm(s) + " "

    private val intents: List<Intent> = listOf(
        Intent(
            listOf("हेलो", "हैलो", "हलो", "हाय", "हाई", "hello", "hi", "hey", "हे", "नमस्ते", "नमस्कार", "सलाम", "राम राम", "प्रणाम"),
            4,
            listOf("नमस्ते! मैं नैना हूँ। बताइए, क्या करूँ?", "हेलो! कहिए, मैं सुन रही हूँ।", "हाय! आज क्या काम है?"),
            listOf("Hello! I'm Naina. What can I do for you?", "Hi there! I'm listening.", "Hey! What do you need?")
        ),
        Intent(
            listOf("सुप्रभात", "गुड मॉर्निंग", "गुड मोर्निंग", "good morning"), 4,
            listOf("सुप्रभात! आपका दिन शानदार हो।", "गुड मॉर्निंग! आज क्या करना है?"),
            listOf("Good morning! Have a great day.", "Good morning! What's on today?")
        ),
        Intent(
            listOf("गुड आफ्टरनून", "शुभ दोपहर", "good afternoon"), 4,
            listOf("नमस्ते! दोपहर की शुभकामनाएँ।"), listOf("Good afternoon!")
        ),
        Intent(
            listOf("गुड इवनिंग", "शुभ संध्या", "good evening"), 4,
            listOf("शुभ संध्या! कहिए, क्या करूँ?"), listOf("Good evening! How can I help?")
        ),
        Intent(
            listOf("गुड नाइट", "शुभ रात्रि", "शुभ रात्री", "good night", "सोने जा रहा", "सोने जा रही"), 5,
            listOf("शुभ रात्रि! अच्छी नींद आए। सुबह मिलते हैं।", "गुड नाइट! मीठे सपने।"),
            listOf("Good night! Sleep well.", "Good night, sweet dreams!")
        ),
        Intent(
            listOf("क्या हाल", "कैसा चल रहा", "क्या चल रहा", "सब बढ़िया", "सब ठीक", "whats up", "what's up", "how are you doing", "how is it going"), 6,
            listOf("सब बढ़िया है! आप सुनाइए।", "मैं मज़े में हूँ। आपका दिन कैसा है?"),
            listOf("All good! How about you?", "Doing great, thanks. How's your day?")
        ),
        Intent(
            listOf("किसने बनाया", "तुम्हें किसने", "तुम्हे किसने", "आपको किसने", "who made you", "who created you", "who built you", "तुम्हारा मालिक", "तुम्हारा क्रिएटर"), 7,
            listOf("मुझे आपने बनवाया है! मैं आपकी अपनी नैना हूँ।"), listOf("You had me built. I'm your very own Naina.")
        ),
        Intent(
            listOf("क्या कर सकती हो", "क्या कर सकते हो", "क्या कर सकती", "तुम क्या क्या", "तुम क्या-क्या", "what can you do", "your features", "help me", "मदद करो", "हेल्प"), 7,
            listOf(
                "मैं कॉल, मैसेज, ऐप खोलना, अलार्म, टाइमर, टॉर्च, वॉल्यूम, सेटिंग, स्क्रीन पर टैप और टाइप, " +
                    "जोड़-घटाना, तारीख, चुटकुले और बातचीत कर सकती हूँ। बस बोलिए।"
            ),
            listOf("I can make calls, send messages, open apps, set alarms and timers, control torch and volume, tap and type on the screen, do maths, tell the date, jokes, and chat. Just ask.")
        ),
        Intent(
            listOf("सॉरी", "माफ़ करना", "माफ करना", "माफ़ कर दो", "sorry"), 4,
            listOf("कोई बात नहीं!", "अरे, कोई बात नहीं।"), listOf("No problem at all!", "It's okay!")
        ),
        Intent(
            listOf("अलविदा", "बाय", "बाय बाय", "bye", "good bye", "goodbye", "फिर मिलते", "चलती हूँ", "चलता हूँ"), 4,
            listOf("अलविदा! जब ज़रूरत हो, \"नैना\" बोल दीजिए।", "फिर मिलते हैं, ध्यान रखिए!"),
            listOf("Goodbye! Say \"Naina\" whenever you need me.", "See you later, take care!")
        ),
        Intent(
            listOf("आई लव यू", "आई लव यू नैना", "i love you", "लव यू", "love you", "तुम मुझे पसंद", "मुझे तुम पसंद"), 5,
            listOf("आप भी मुझे बहुत अच्छे लगते हैं! मैं हमेशा आपकी मदद के लिए हूँ।", "अरे वाह, शुक्रिया! आपका साथ मुझे अच्छा लगता है।"),
            listOf("Aww, thank you! I'm always here for you.", "That's sweet. I enjoy working with you!")
        ),
        Intent(
            listOf("तुम अच्छी हो", "तुम बहुत अच्छी", "बहुत अच्छी हो", "तुम स्मार्ट", "you are good", "youre good", "you are smart", "you are great", "well done", "शाबाश", "बढ़िया काम", "अच्छा काम"), 6,
            listOf("शुक्रिया! आपकी तारीफ़ से हौसला मिलता है।", "बहुत बहुत धन्यवाद!"),
            listOf("Thank you, that means a lot!", "Thanks! Glad I could help.")
        ),
        Intent(
            listOf("बोर हो रहा", "बोर हो रही", "बोर", "bored", "i am bored", "मन नहीं लग रहा"), 6,
            listOf("चलिए मन बहलाते हैं! चुटकुला सुनेंगे? बोलिए \"चुटकुला सुनाओ\"।", "बोर हो रहे हैं? मैं एक चुटकुला सुनाऊँ, या कुछ सवाल-जवाब करें?"),
            listOf("Let's fix that! Say \"tell me a joke\".", "Bored? How about a joke or a quick quiz of maths?")
        ),
        Intent(
            listOf("उदास", "दुखी", "मन ठीक नहीं", "मूड ख़राब", "मूड खराब", "i am sad", "feeling sad", "feeling low", "sad"), 6,
            listOf(
                "सुनकर बुरा लगा। गहरी साँस लीजिए। अगर बात करना चाहें तो मैं सुन रही हूँ, और अगर बहुत भारी लगे तो किसी अपने से ज़रूर बात कीजिए।"
            ),
            listOf("I'm sorry you feel that way. Take a slow breath. I'm here to listen, and if it feels heavy, please talk to someone close to you.")
        ),
        Intent(
            listOf("चुटकुला", "जोक", "joke", "हँसाओ", "हंसाओ", "कुछ मज़ेदार", "कुछ मजेदार", "make me laugh"), 6,
            listOf(
                "टीचर ने पूछा, बताओ ग़लती करने वाला इंसान कौन? बच्चा बोला, जो पेंसिल से लिखता है, क्योंकि उसके पास रबर होता है।",
                "पप्पू ने फ़ोन से कहा, तुम बहुत स्मार्ट हो। फ़ोन बोला, तो फिर मुझे चार्ज पर लगाओ, मैं और स्मार्ट हो जाऊँगा।",
                "एक आदमी डॉक्टर के पास गया, बोला डॉक्टर साहब, मुझे भूलने की बीमारी है। डॉक्टर ने कहा, कब से? वो बोला, कब से क्या?",
                "मम्मी ने पूछा, बेटा परीक्षा कैसी रही? बेटा बोला, परीक्षा तो अच्छी थी, बस सवाल ग़लत पूछे गए।",
                "अलार्म घड़ी बोली, मैं तुम्हें रोज़ जगाती हूँ। इंसान बोला, और मैं तुम्हें रोज़ सुला देता हूँ।",
                "दो मच्छर बात कर रहे थे। एक बोला, आज रात कहाँ चलें? दूसरा बोला, जहाँ कोई सो रहा हो और पंखा बंद हो।"
            ),
            listOf(
                "Why did the phone go to school? To get smarter.",
                "I told my alarm clock a joke. It didn't laugh, it just kept ringing.",
                "Why don't programmers like nature? Too many bugs.",
                "What do you call a sleeping bull? A bulldozer."
            )
        ),
        Intent(
            listOf("मोटिवेट", "प्रेरणा", "motivate", "motivation", "inspire me", "हौसला दो", "हिम्मत दो"), 6,
            listOf(
                "छोटे कदम भी चलते रहें तो मंज़िल पास आती है। आज बस एक काम पूरा कीजिए।",
                "ग़लतियाँ सीखने का हिस्सा हैं। रुकिए मत, एक कोशिश और।",
                "आप जितना सोचते हैं, उससे ज़्यादा कर सकते हैं। शुरू कीजिए, बाकी रास्ता बनता जाएगा।"
            ),
            listOf("Small steps still get you there. Finish just one thing today.", "Mistakes are part of learning. One more try.", "You can do more than you think. Start, and the path appears.")
        ),
        Intent(
            listOf("तुम्हारा नाम क्या", "तुम्हारा नाम", "आपका नाम क्या", "what is your name", "whats your name", "who are you", "तुम कौन हो", "आप कौन हो"), 6,
            listOf("मेरा नाम नैना है, आपकी आवाज़ वाली असिस्टेंट।"), listOf("My name is Naina, your voice assistant.")
        ),
        Intent(
            listOf("क्या तुम इंसान", "क्या तुम रोबोट", "are you human", "are you a robot", "are you real", "are you ai"), 7,
            listOf("मैं इंसान नहीं, एक AI असिस्टेंट हूँ जो आपके फ़ोन में रहती है।"), listOf("I'm not human, I'm an AI assistant living in your phone.")
        ),
        Intent(
            listOf("तुम्हारी उम्र", "तुम्हारी उमर", "कितने साल की हो", "how old are you"), 6,
            listOf("मैं अभी नई-नई हूँ, रोज़ कुछ नया सीखती हूँ।"), listOf("I'm pretty new, and I learn something every day.")
        ),
        Intent(
            listOf("कहाँ रहती हो", "कहां रहती हो", "where do you live"), 6,
            listOf("आपके फ़ोन में, जहाँ से आप बुलाएँ वहीं हाज़िर।"), listOf("In your phone, right where you call me.")
        ),
        Intent(
            listOf("सिक्का उछालो", "सिक्का उछाल", "टॉस करो", "टॉस", "flip a coin", "toss a coin", "heads or tails"), 5,
            emptyList(), emptyList()
        ),
        Intent(
            listOf("पासा फेंको", "पासा", "डाइस", "roll a dice", "roll a die", "roll dice"), 5,
            emptyList(), emptyList()
        ),
    )

    // ------------------------------------------------------------------ numbers

    private val numWords: Map<String, Int> = run {
        val list = listOf(
            "शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ", "दस", "ग्यारह", "बारह", "तेरह", "चौदह",
            "पंद्रह", "सोलह", "सत्रह", "अठारह", "उन्नीस", "बीस", "इक्कीस", "बाईस", "तेईस", "चौबीस", "पच्चीस", "छब्बीस",
            "सत्ताईस", "अट्ठाईस", "उनतीस", "तीस", "इकतीस", "बत्तीस", "तैंतीस", "चौंतीस", "पैंतीस", "छत्तीस", "सैंतीस",
            "अड़तीस", "उनतालीस", "चालीस", "इकतालीस", "बयालीस", "तैंतालीस", "चौवालीस", "पैंतालीस", "छियालीस", "सैंतालीस",
            "अड़तालीस", "उनचास", "पचास", "इक्यावन", "बावन", "तिरपन", "चौवन", "पचपन", "छप्पन", "सत्तावन", "अट्ठावन",
            "उनसठ", "साठ", "इकसठ", "बासठ", "तिरसठ", "चौंसठ", "पैंसठ", "छियासठ", "सड़सठ", "अड़सठ", "उनहत्तर", "सत्तर",
            "इकहत्तर", "बहत्तर", "तिहत्तर", "चौहत्तर", "पचहत्तर", "छिहत्तर", "सतहत्तर", "अठहत्तर", "उन्यासी", "अस्सी",
            "इक्यासी", "बयासी", "तिरासी", "चौरासी", "पचासी", "छियासी", "सत्तासी", "अट्ठासी", "नवासी", "नब्बे",
            "इक्यानवे", "बानवे", "तिरानवे", "चौरानवे", "पचानवे", "छियानवे", "सत्तानवे", "अट्ठानवे", "निन्यानवे", "सौ"
        )
        val m = HashMap<String, Int>()
        list.forEachIndexed { i, w -> m[CommandParser.norm(w)] = i }
        for ((w, v) in listOf("पांच" to 5, "छः" to 6, "छे" to 6, "पन्द्रह" to 15, "हज़ार" to 1000, "हजार" to 1000,
            "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
            "eight" to 8, "nine" to 9, "ten" to 10, "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "hundred" to 100)) {
            m[CommandParser.norm(w)] = v
        }
        m
    }

    private val plusWords = setOf("जोड़", "जोड़ो", "जोड़ें", "जोड़िए", "प्लस", "plus", "add", "added", "जोडो", "जोड")
    private val minusWords = setOf("घटा", "घटाओ", "घटाइए", "माइनस", "minus", "subtract", "घटाकर")
    private val timesWords = setOf("गुणा", "गुना", "times", "multiplied", "multiply", "into", "गुणा करो")
    private val divWords = setOf("भाग", "divided", "divide", "बाय")

    private fun calc(raw: String, hindi: Boolean): String? {
        var s = raw.lowercase()
        s = s.replace(Regex("(\\d)\\s*\\+\\s*(\\d)"), "$1 plus $2")
            .replace(Regex("(\\d)\\s*-\\s*(\\d)"), "$1 minus $2")
            .replace(Regex("(\\d)\\s*[x×*]\\s*(\\d)"), "$1 times $2")
            .replace(Regex("(\\d)\\s*[/÷]\\s*(\\d)"), "$1 divided $2")
        val toks = CommandParser.norm(s).split(' ').filter { it.isNotEmpty() }
        val nums = ArrayList<Pair<Int, Double>>() // index, value
        var op: Char? = null
        var opIdx = -1
        for ((i, t) in toks.withIndex()) {
            val v = t.toDoubleOrNull() ?: numWords[t]?.toDouble()
            if (v != null) {
                nums.add(i to v)
                continue
            }
            if (op == null) {
                op = when {
                    plusWords.any { CommandParser.norm(it) == t } -> '+'
                    minusWords.any { CommandParser.norm(it) == t } -> '-'
                    timesWords.any { CommandParser.norm(it) == t } -> '*'
                    divWords.any { CommandParser.norm(it) == t } -> '/'
                    else -> null
                }
                if (op != null) opIdx = i
            }
        }
        if (op == null || nums.size != 2) return null
        val a = nums[0].second
        val b = nums[1].second
        if (op == '/' && b == 0.0) return if (hindi) "शून्य से भाग नहीं दिया जा सकता।" else "You can't divide by zero."
        val r = when (op) {
            '+' -> a + b
            '-' -> a - b
            '*' -> a * b
            else -> a / b
        }
        fun f(x: Double): String = if (x == Math.floor(x) && Math.abs(x) < 1e12) x.toLong().toString() else String.format("%.2f", x).trimEnd('0').trimEnd('.')
        val word = if (hindi) when (op) { '+' -> "जोड़"; '-' -> "घटा"; '*' -> "गुणा"; else -> "भाग" }
        else when (op) { '+' -> "plus"; '-' -> "minus"; '*' -> "times"; else -> "divided by" }
        return if (hindi) "${f(a)} $word ${f(b)} बराबर ${f(r)}" else "${f(a)} $word ${f(b)} is ${f(r)}"
    }

    // ------------------------------------------------------------------ date

    private val days = listOf("रविवार", "सोमवार", "मंगलवार", "बुधवार", "गुरुवार", "शुक्रवार", "शनिवार")
    private val daysEn = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    private val months = listOf(
        "जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर"
    )
    private val monthsEn = listOf(
        "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"
    )

    private fun dateReply(t: String, hindi: Boolean): String? {
        val c = Calendar.getInstance()
        val dow = c.get(Calendar.DAY_OF_WEEK) - 1
        val d = c.get(Calendar.DAY_OF_MONTH)
        val m = c.get(Calendar.MONTH)
        val y = c.get(Calendar.YEAR)
        return when {
            has(t, "कौन सा दिन", "कौन सा वार", "आज क्या वार", "what day", "which day", "आज कौनसा दिन") ->
                if (hindi) "आज ${days[dow]} है।" else "Today is ${daysEn[dow]}."
            has(t, "तारीख", "तारिख", "date today", "todays date", "what is the date", "whats the date", "आज की डेट", "आज की date", "कौन सी तारीख", "कौन सा महीना", "which month") ->
                if (hindi) "आज ${days[dow]}, $d ${months[m]} $y है।" else "Today is ${daysEn[dow]}, ${monthsEn[m]} $d, $y."
            has(t, "कौन सा साल", "कौन सा वर्ष", "which year", "what year") ->
                if (hindi) "अभी $y चल रहा है।" else "It's $y."
            else -> null
        }
    }

    private fun has(t: String, vararg keys: String) = keys.any { t.contains(CommandParser.norm(it)) }

    // ------------------------------------------------------------------ main entry

    /** @param hindi true = answer in Hindi, false = English. */
    fun reply(raw: String, hindi: Boolean): String? {
        val t = CommandParser.norm(raw)
        if (t.isEmpty()) return null
        val words = t.split(' ').filter { it.isNotEmpty() }
        val padded = " $t "

        // "बोलो ..." / "say ..." : repeat after me
        for (p in listOf("बोलो ", "बोल ", "say ", "repeat after me ")) {
            if (t.startsWith(p) && words.size in 2..20) {
                val rest = t.removePrefix(p).trim()
                if (rest.isNotBlank()) return rest
            }
        }

        calc(raw, hindi)?.let { return it }
        dateReply(t, hindi)?.let { return it }

        for (iv in intents) {
            if (words.size > iv.maxWords) continue
            if (iv.keys.none { k -> padded.contains(n(k)) }) continue
            val key = iv.keys.first()
            return when (key) {
                "सिक्का उछालो" -> if (Random.nextBoolean()) (if (hindi) "सिक्का उछाला, सामने आया चित।" else "I flipped it: heads.")
                else (if (hindi) "सिक्का उछाला, सामने आया पट।" else "I flipped it: tails.")
                "पासा फेंको" -> {
                    val v = Random.nextInt(1, 7)
                    if (hindi) "पासा फेंका, $v आया।" else "I rolled a $v."
                }
                else -> (if (hindi) iv.hi else iv.en).random()
            }
        }
        return null
    }
}
