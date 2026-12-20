package com.riko.ai.control

/**
 * Pure, unit-testable intent parser for Riko AI voice control commands:
 * - "open youtube" / "launch whatsapp" / "open settings"
 * - "search funny cats on youtube" / "open youtube and search lo-fi music"
 * - "install telegram" / "install an app" / "download spotify"
 * - "search what is star" / "google how tall is mount everest"
 * - "turn on flashlight" / "turn off flashlight"
 * - "stop listening" / "exit conversation"
 */
sealed class RikoControlIntent {
    data class OpenApp(val appName: String) : RikoControlIntent()
    data class SearchYouTube(val query: String) : RikoControlIntent()
    data class InstallApp(val appQuery: String) : RikoControlIntent()
    data class WebSearch(val query: String, val alsoAnswerWithAi: Boolean = true) : RikoControlIntent()
    data class ToggleFlashlight(val enable: Boolean) : RikoControlIntent()
    data class OpenSystemSettings(val section: String) : RikoControlIntent()
    data object StopConversation : RikoControlIntent()
}

object RikoCommandParser {

    private val STOP_PHRASES = setOf(
        "stop listening",
        "stop conversation",
        "exit conversation",
        "pause listening",
        "go to sleep",
        "goodbye",
        "bye riko",
        "goodbye riko",
        "stop riko"
    )

    fun parse(rawUtterance: String): RikoControlIntent? {
        val cleaned = rawUtterance
            .trim()
            .trimEnd('.', '!', '?')
            .replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return null
        val lower = cleaned.lowercase()

        // 1. Stop / pause continuous conversation mode
        if (lower in STOP_PHRASES) {
            return RikoControlIntent.StopConversation
        }

        // 2. Flashlight / torch toggle
        if ("flashlight" in lower || "torch" in lower) {
            if ("off" in lower || "disable" in lower || "close" in lower) {
                return RikoControlIntent.ToggleFlashlight(enable = false)
            }
            if ("on" in lower || "enable" in lower || "open" in lower || "start" in lower) {
                return RikoControlIntent.ToggleFlashlight(enable = true)
            }
        }

        // 3. YouTube search ("open youtube and search X", "search X on youtube", "play X on youtube")
        Regex("^(?:please\\s+)?(?:open\\s+youtube\\s+(?:and\\s+)?(?:search|play)(?:\\s+for)?|search\\s+(?:on\\s+youtube\\s+(?:for\\s+)?)|play)\\s+(.+?)(?:\\s+on\\s+youtube)?$", RegexOption.IGNORE_CASE)
            .find(cleaned)
            ?.let { match ->
                val rawQuery = match.groupValues[1].trim()
                if ("youtube" in lower && rawQuery.isNotBlank()) {
                    return RikoControlIntent.SearchYouTube(rawQuery)
                }
            }

        Regex("^(?:please\\s+)?search\\s+(.+?)\\s+(?:on|in)\\s+youtube$", RegexOption.IGNORE_CASE)
            .find(cleaned)
            ?.let { match ->
                val q = match.groupValues[1].removePrefix("for ").trim()
                if (q.isNotBlank()) return RikoControlIntent.SearchYouTube(q)
            }

        // 4. Install / download app ("install an app", "install whatsapp", "download telegram")
        Regex("^(?:please\\s+)?(?:can\\s+you\\s+)?(?:install|download|get)\\s+(.+?)(?:\\s+(?:from|on|in)\\s+(?:the\\s+)?play\\s*store)?$", RegexOption.IGNORE_CASE)
            .find(cleaned)
            ?.let { match ->
                val target = match.groupValues[1]
                    .replace(Regex("\\s+app$", RegexOption.IGNORE_CASE), "")
                    .trim()
                return if (target.lowercase() in setOf("an", "a", "an app", "app", "apps", "some app")) {
                    RikoControlIntent.InstallApp("")
                } else {
                    RikoControlIntent.InstallApp(target)
                }
            }

        // 5. System settings shortcuts ("open wifi settings", "open bluetooth", "open settings")
        if (lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("go to ")) {
            val target = cleaned.replaceFirst(Regex("^(?:open|launch|go\\s+to)\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("^(?:the\\s+)"), "")
                .replace(Regex("\\s+app$", RegexOption.IGNORE_CASE), "")
                .trim()
            val targetLower = target.lowercase()

            when {
                targetLower == "wifi" || targetLower == "wi-fi" || targetLower == "wifi settings" || targetLower == "wi-fi settings" ->
                    return RikoControlIntent.OpenSystemSettings("wifi")
                targetLower == "bluetooth" || targetLower == "bluetooth settings" ->
                    return RikoControlIntent.OpenSystemSettings("bluetooth")
                targetLower == "settings" || targetLower == "phone settings" ->
                    return RikoControlIntent.OpenSystemSettings("main")
                targetLower.isNotBlank() ->
                    return RikoControlIntent.OpenApp(target)
            }
        }

        // 6. Web / Google Search ("search what is star", "search for ...", "google ...")
        Regex("^(?:please\\s+)?(?:search\\s+(?:on\\s+google\\s+)?(?:for\\s+)?|google\\s+|look\\s+up\\s+)(.+)$", RegexOption.IGNORE_CASE)
            .find(cleaned)
            ?.let { match ->
                val query = match.groupValues[1].trim()
                if (query.isNotBlank()) {
                    return RikoControlIntent.WebSearch(query = query, alsoAnswerWithAi = true)
                }
            }

        return null
    }
}
