package com.riko.ai.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Real-time conversational AI client powered by Gemini (`gemini-4-hydrogen` / `gemini-3.5-flash-lite`).
 * Supports Google AI Studio Authorization Keys (`AQ.*`) over the Gemini Interactions API (`v1/interactions`)
 * with automatic fallback to Vertex AI Express Mode (`aiplatform.googleapis.com`) for cloud-scoped `AQ.*` keys.
 */
class RikoAiClient {

    private data class Turn(val role: String, val text: String)

    private enum class EndpointRoute {
        GEMINI_INTERACTIONS_V1,
        GEMINI_INTERACTIONS_V1BETA,
        VERTEX_EXPRESS
    }

    private var previousInteractionId: String? = null
    private val localHistory = ArrayDeque<Turn>()
    private var preferredRoute: EndpointRoute? = null

    fun resetConversation() {
        previousInteractionId = null
        localHistory.clear()
    }

    suspend fun chat(
        userMessage: String,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanInput = userMessage.trim()
        if (cleanInput.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Empty message"))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Missing API key. Tap the Key icon in the header to add your key.")
            )
        }

        val routes = buildRouteOrder()
        var lastError: Throwable? = null

        for (route in routes) {
            val attempt = when (route) {
                EndpointRoute.GEMINI_INTERACTIONS_V1 ->
                    callInteractionsApi(
                        baseUrl = "https://generativelanguage.googleapis.com/v1/interactions",
                        userMessage = cleanInput,
                        apiKey = apiKey
                    )
                EndpointRoute.GEMINI_INTERACTIONS_V1BETA ->
                    callInteractionsApi(
                        baseUrl = "https://generativelanguage.googleapis.com/v1beta/interactions",
                        userMessage = cleanInput,
                        apiKey = apiKey
                    )
                EndpointRoute.VERTEX_EXPRESS ->
                    callVertexExpress(
                        userMessage = cleanInput,
                        apiKey = apiKey
                    )
            }

            if (attempt.isSuccess) {
                preferredRoute = route
                val reply = attempt.getOrThrow()
                appendHistory("user", cleanInput)
                appendHistory("model", reply)
                return@withContext Result.success(reply)
            } else {
                lastError = attempt.exceptionOrNull()
            }
        }

        Result.failure(lastError ?: IllegalStateException("Unable to reach Riko AI service"))
    }

    private fun buildRouteOrder(): List<EndpointRoute> {
        val all = listOf(
            EndpointRoute.GEMINI_INTERACTIONS_V1,
            EndpointRoute.VERTEX_EXPRESS,
            EndpointRoute.GEMINI_INTERACTIONS_V1BETA
        )
        val cached = preferredRoute ?: return all
        return listOf(cached) + all.filter { it != cached }
    }

    private fun appendHistory(role: String, text: String) {
        localHistory.addLast(Turn(role, text))
        while (localHistory.size > 16) {
            localHistory.removeFirst()
        }
    }

    private fun callInteractionsApi(
        baseUrl: String,
        userMessage: String,
        apiKey: String
    ): Result<String> {
        val modelsToTry = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite")
        var lastErr: Throwable? = null

        for (model in modelsToTry) {
            val attempt = executeSingleInteractionCall(
                url = baseUrl,
                model = model,
                userMessage = userMessage,
                prevId = previousInteractionId,
                apiKey = apiKey
            )
            if (attempt.isSuccess) return attempt

            // If stored previous_interaction_id expired, retry once fresh without prevId
            if (previousInteractionId != null) {
                previousInteractionId = null
                val retryFresh = executeSingleInteractionCall(
                    url = baseUrl,
                    model = model,
                    userMessage = userMessage,
                    prevId = null,
                    apiKey = apiKey
                )
                if (retryFresh.isSuccess) return retryFresh
                lastErr = retryFresh.exceptionOrNull()
            } else {
                lastErr = attempt.exceptionOrNull()
            }
        }

        return Result.failure(lastErr ?: IllegalStateException("Interactions API call failed"))
    }

    private fun executeSingleInteractionCall(
        url: String,
        model: String,
        userMessage: String,
        prevId: String?,
        apiKey: String
    ): Result<String> = runCatching {
        val payload = JSONObject().apply {
            put("model", model)
            put("system_instruction", RIKO_SYSTEM_INSTRUCTION)
            put("input", userMessage)
            if (!prevId.isNullOrBlank()) {
                put("previous_interaction_id", prevId)
            }
            put(
                "generation_config",
                JSONObject().apply {
                    put("thinking_level", "minimal")
                }
            )
        }

        val responseText = postJson(
            endpointUrl = url,
            bodyJson = payload.toString(),
            headers = mapOf("x-goog-api-key" to apiKey)
        )

        val json = JSONObject(responseText)
        val newId = json.optString("id", "").takeIf { it.isNotBlank() }
        if (newId != null) {
            previousInteractionId = newId
        }

        val extracted = parseInteractionOutputText(json)
        if (extracted.isBlank()) {
            throw IllegalStateException("Empty model response from $model")
        }
        extracted
    }

    private fun callVertexExpress(
        userMessage: String,
        apiKey: String
    ): Result<String> {
        val modelsToTry = listOf(
            "gemini-4-hydrogen",
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite"
        )
        var lastErr: Throwable? = null

        for (model in modelsToTry) {
            val attempt = runCatching {
                val url =
                    "https://aiplatform.googleapis.com/v1beta1/publishers/google/models/$model:generateContent?key=$apiKey"

                val contentsArray = JSONArray()
                for (turn in localHistory) {
                    contentsArray.put(
                        JSONObject().apply {
                            put("role", turn.role)
                            put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", turn.text))
                            )
                        }
                    )
                }
                contentsArray.put(
                    JSONObject().apply {
                        put("role", "user")
                        put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", userMessage))
                        )
                    }
                )

                val body = JSONObject().apply {
                    put(
                        "systemInstruction",
                        JSONObject().apply {
                            put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", RIKO_SYSTEM_INSTRUCTION))
                            )
                        }
                    )
                    put("contents", contentsArray)
                }

                val responseText = postJson(
                    endpointUrl = url,
                    bodyJson = body.toString(),
                    headers = emptyMap()
                )
                val parsed = parseCandidatesOutputText(JSONObject(responseText))
                if (parsed.isBlank()) {
                    throw IllegalStateException("Empty Vertex response from $model")
                }
                parsed
            }

            if (attempt.isSuccess) return attempt
            lastErr = attempt.exceptionOrNull()
        }

        return Result.failure(lastErr ?: IllegalStateException("Vertex Express call failed"))
    }

    private fun postJson(
        endpointUrl: String,
        bodyJson: String,
        headers: Map<String, String>
    ): String {
        val connection = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 35_000
            doInput = true
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }

        try {
            connection.outputStream.use { os ->
                os.write(bodyJson.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val body = stream?.let { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()

            if (code !in 200..299) {
                val apiMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { !it.isNullOrBlank() } ?: "HTTP $code"
                throw IllegalStateException("$apiMsg ($code)")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val RIKO_SYSTEM_INSTRUCTION =
            "You are Riko AI, a friendly, sharp, and natural personal voice assistant on Android. " +
                "Speak like a real human assistant: be warm, concise, and helpful (1 to 3 sentences " +
                "for quick voice questions, or clear steps when asked for detail). Avoid raw markdown " +
                "asterisks, hashtags, or code fences so your reply sounds completely natural aloud."

        internal fun parseInteractionOutputText(root: JSONObject): String {
            val direct = root.optString("output_text", "").trim()
            if (direct.isNotEmpty()) return direct

            val steps = root.optJSONArray("steps") ?: return ""
            val texts = mutableListOf<String>()
            for (i in 0 until steps.length()) {
                val step = steps.optJSONObject(i) ?: continue
                if (step.optString("type") == "model_output") {
                    val content = step.optJSONArray("content") ?: continue
                    for (j in 0 until content.length()) {
                        val item = content.optJSONObject(j) ?: continue
                        if (item.optString("type") == "text") {
                            val t = item.optString("text", "").trim()
                            if (t.isNotEmpty()) texts.add(t)
                        }
                    }
                }
            }
            return texts.joinToString("\n").trim()
        }

        internal fun parseCandidatesOutputText(root: JSONObject): String {
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return ""
            val builder = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val t = part.optString("text", "")
                if (t.isNotBlank()) {
                    if (builder.isNotEmpty()) builder.append("\n")
                    builder.append(t.trim())
                }
            }
            return builder.toString().trim()
        }

        /**
         * Cleans markdown formatting symbols so Android TextToSpeech reads Riko's
         * reply smoothly like a real human voice assistant.
         */
        fun cleanForSpeech(rawText: String): String {
            return rawText
                .replace(Regex("```[\\s\\S]*?```"), " ")
                .replace(Regex("[*_`#~]+"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
