package com.riko.ai.voice

import com.riko.ai.control.RikoCommandParser

/**
 * Determines whether a recognized speech segment looks like a mid-sentence pause
 * so Riko waits patiently like a real human until the user finishes their question.
 */
object RikoTurnDetector {

    private val TRAILING_INCOMPLETE_TOKENS = setOf(
        "and", "or", "but", "because", "so", "if", "when", "while",
        "about", "for", "to", "in", "on", "at", "with", "of", "from", "by", "like",
        "the", "a", "an", "my", "your", "this", "that",
        "what", "who", "how", "why", "where", "which",
        "is", "are", "was", "were", "can", "could", "would", "should", "will", "please"
    )

    private val INCOMPLETE_STARTER_PHRASES = setOf(
        "can you",
        "could you",
        "would you",
        "will you",
        "tell me",
        "please tell me",
        "let me know",
        "do you know",
        "i want",
        "i want to",
        "i need",
        "i need to",
        "what is",
        "what are",
        "who is",
        "how do",
        "how to",
        "how can",
        "explain"
    )

    private val COMPLETE_SHORT_UTTERANCES = setOf(
        "hi", "hello", "hey", "thanks", "thank you", "okay", "ok",
        "yes", "no", "sure", "stop", "good morning", "good night",
        "who are you", "how are you", "what can you do"
    )

    private val INCOMPLETE_TRAILING_PHRASES = listOf(
        "tell me",
        "show me",
        "help me",
        "give me",
        "let me know",
        "explain",
        "find out"
    )

    fun seemsIncompleteQuestion(utterance: String): Boolean {
        val cleaned = utterance.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return false

        // Complete device commands ("open youtube", "install telegram", etc.) should fire immediately
        if (RikoCommandParser.parse(cleaned) != null) return false

        val lower = cleaned.lowercase().trimEnd(',', ';', '-', ':')
        if (lower in COMPLETE_SHORT_UTTERANCES) return false
        if (lower in INCOMPLETE_STARTER_PHRASES) return true
        if (INCOMPLETE_TRAILING_PHRASES.any { lower == it || lower.endsWith(" $it") }) return true

        val words = lower.split(" ").filter { it.isNotBlank() }
        val lastWord = words.lastOrNull()?.replace(Regex("[^a-z]"), "").orEmpty()
        if (lastWord in TRAILING_INCOMPLETE_TOKENS) return true

        // Single dangling word that isn't a greeting or command
        if (words.size == 1 && lastWord.length <= 4 && lastWord !in COMPLETE_SHORT_UTTERANCES) {
            return true
        }

        return false
    }

    fun combineBufferedParts(prefix: String, continuation: String): String {
        val p = prefix.trim()
        val c = continuation.trim()
        return when {
            p.isEmpty() -> c
            c.isEmpty() -> p
            else -> "$p $c".replace(Regex("\\s+"), " ")
        }
    }
}
