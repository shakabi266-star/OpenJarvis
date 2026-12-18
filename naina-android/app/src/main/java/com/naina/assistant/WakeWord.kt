package com.naina.assistant

/** Finds the wake word "Naina" in what the speech recogniser heard. */
object WakeWord {
    private val variants = listOf(
        "naina", "nayna", "naena", "naiyna", "nena",
        "नैना", "नयना", "नेना", "नाइना", "नायना", "नैनां"
    )

    /**
     * Returns the text that follows the wake word (possibly empty) or null when the
     * wake word was not said.
     */
    fun extract(heard: String): String? {
        val lower = heard.lowercase()
        var bestIdx = -1
        var bestLen = 0
        for (v in variants) {
            val i = lower.indexOf(v)
            if (i >= 0 && (bestIdx < 0 || i < bestIdx)) {
                bestIdx = i
                bestLen = v.length
            }
        }
        if (bestIdx < 0) return null
        return heard.substring(bestIdx + bestLen).trimStart { !it.isLetterOrDigit() }.trim()
    }
}
