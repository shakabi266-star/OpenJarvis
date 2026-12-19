package com.naina.assistant

/**
 * The small offline recogniser often hears a command word almost right ("खोलों", "लगाउ", "टॉच").
 * This snaps such near-misses to the real command word. It only touches words that are one letter
 * away from a command word, so app and contact names are left alone.
 */
object SpeechFix {
    private val lexicon = listOf(
        "खोलो", "लगाओ", "बंद", "चालू", "करो", "भेजो", "बताओ", "दिखाओ", "बढ़ाओ", "घटाओ", "बजाओ", "चलाओ",
        "अलार्म", "टाइमर", "टॉर्च", "वॉल्यूम", "ब्लूटूथ", "वाईफाई", "सेटिंग", "मैसेज", "स्क्रीनशॉट",
        "कैमरा", "कॉल", "बैटरी", "नोटिफिकेशन", "वापस", "होम", "स्क्रॉल", "नीचे", "ऊपर", "सर्च",
        "रुको", "मिनट", "सेकंड", "घंटे", "बजे", "सुबह", "शाम", "रात", "आवाज़", "आवाज", "कम", "ज़्यादा"
    ).map { CommandParser.norm(it) }.toSet()

    private val exact = mapOf(
        "टॉच" to "टॉर्च", "टोर्च" to "टॉर्च", "टार्च" to "टॉर्च", "तोर्च" to "टॉर्च",
        "अलारम" to "अलार्म", "अलाराम" to "अलार्म", "अलर्ट" to "अलार्म",
        "वाइफाइ" to "वाईफाई", "वाइफाई" to "वाईफाई", "वाई फाई" to "वाईफाई",
        "खोलों" to "खोलो", "खोलू" to "खोलो", "खुलो" to "खोलो",
        "लगाउ" to "लगाओ", "लगाव" to "लगाओ", "लगा दो" to "लगाओ",
        "बन्द" to "बंद", "चालु" to "चालू"
    )

    fun apply(raw: String): String {
        var t = CommandParser.norm(raw)
        for ((bad, good) in exact) {
            val b = CommandParser.norm(bad)
            if (b.contains(' ')) t = t.replace(b, CommandParser.norm(good))
        }
        val out = t.split(' ').filter { it.isNotEmpty() }.map { w ->
            val e = exact[w]
            when {
                e != null -> CommandParser.norm(e)
                w in lexicon || w.length < 4 -> w
                else -> lexicon.firstOrNull { it.length >= 4 && Math.abs(it.length - w.length) <= 1 && lev(it, w) == 1 } ?: w
            }
        }
        return out.joinToString(" ")
    }

    private fun lev(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(
                d[i - 1][j] + 1, d[i][j - 1] + 1,
                d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
            )
        }
        return d[a.length][b.length]
    }
}
