package com.riko.ai.voice

/**
 * Detects the "Riko" wake word across common English / Indian-English STT
 * spellings ("riko", "rico", "reko", "reeko", etc.) and extracts any trailing
 * voice command spoken in the same breath.
 */
object RikoWakeWordMatcher {

    private val WAKE_VARIANTS = setOf(
        "riko",
        "rico",
        "rikko",
        "reko",
        "reco",
        "reeko",
        "reeco",
        "rikho",
        "reekho",
        "ryko",
        "riku"
    )

    private val WORD_REGEX = Regex("[A-Za-z]+")

    fun containsWakeWord(transcript: String): Boolean {
        if (transcript.isBlank()) return false
        return WORD_REGEX.findAll(transcript).any { match ->
            match.value.lowercase() in WAKE_VARIANTS
        }
    }

    /**
     * Returns the spoken command following the wake word (e.g.,
     * "Hey Riko what's the weather today" -> "what's the weather today"),
     * or an empty string if the user only said "Riko" / "Hey Riko".
     */
    fun extractCommandAfterWakeWord(transcript: String): String {
        if (transcript.isBlank()) return ""
        val wakeMatch = WORD_REGEX.findAll(transcript).firstOrNull { match ->
            match.value.lowercase() in WAKE_VARIANTS
        } ?: return ""

        val afterIndex = wakeMatch.range.last + 1
        if (afterIndex >= transcript.length) return ""

        return transcript.substring(afterIndex)
            .trimStart(' ', ',', '.', '!', '?', ':', ';', '-')
            .trim()
    }
}
