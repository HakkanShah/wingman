package com.hakkanshah.wingman.core.ai

import com.hakkanshah.wingman.core.context.PromptMessage
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class GeminiProvider(
    private val client: OkHttpClient,
    private val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta",
) : LlmProvider {

    /** Models that turned the thinking option down. */
    private val plain: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun stream(config: ProviderConfig, request: LlmRequest): Flow<String> = flow {
        val model = modelName(config); val brief = brief(model).takeIf { model !in plain }
        var retry = false
        emitAll(call(config, request, brief).catch { e ->
            if (brief != null && e is LlmError.BadRequest && e.detail != "too large") retry = true else throw e
        })
        if (retry) { emitAll(call(config, request, null)); plain += model }
    }

    /** As little thinking as the model allows. It comes before the first word, and a chat reply gains little from it. */
    private fun brief(model: String): Pair<String, JsonPrimitive>? = when {
        "2.5-flash" in model -> "thinkingBudget" to JsonPrimitive(0)
        MINIMAL.containsMatchIn(model) -> "thinkingLevel" to JsonPrimitive("minimal")
        LEVELS.containsMatchIn(model) -> "thinkingLevel" to JsonPrimitive("low")
        else -> null
    }

    private fun call(config: ProviderConfig, request: LlmRequest, brief: Pair<String, JsonPrimitive>?): Flow<String> {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { request.messages.filter { it.role == PromptMessage.Role.SYSTEM }.forEach { addJsonObject { put("text", it.text) } } }
            }
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { request.messages.filter { it.role == PromptMessage.Role.USER }.forEach { addJsonObject { put("text", it.text) } } }
                }
            }
            putJsonObject("generationConfig") {
                put("temperature", config.temperature ?: request.temperature)
                // Thinking may share this allowance, so leave headroom above what the replies need.
                put("maxOutputTokens", request.maxTokens * 2)
                brief?.let { (name, value) -> putJsonObject("thinkingConfig") { put(name, value) } }
                if (request.json) put("responseMimeType", "application/json")
            }
        }
        val http = Request.Builder()
            .url("$baseUrl/models/${modelName(config)}:streamGenerateContent?alt=sse")
            // In a header rather than the query string so it cannot end up in URL logs.
            .header("x-goog-api-key", config.apiKey.trim())
            .post(body.toString().toRequestBody(JSON)).build()
        return client.sse(http, config.model).mapNotNull(::delta)
    }

    override suspend fun models(config: ProviderConfig): List<String> {
        val http = Request.Builder().url("$baseUrl/models?pageSize=200").header("x-goog-api-key", config.apiKey.trim()).get().build()
        val root = LlmJson.parseToJsonElement(client.fetch(http, config.model)).jsonObject
        return (root["models"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .filter { m -> (m["supportedGenerationMethods"] as? JsonArray).orEmpty().any { (it as? JsonPrimitive)?.contentOrNull == "generateContent" } }
            .mapNotNull { string(it, "name")?.removePrefix("models/") }
            .filterNot { NOT_CHAT.containsMatchIn(it) }
            .sorted()
    }

    private fun modelName(c: ProviderConfig) = c.model.trim().removePrefix("models/")

    private fun delta(data: String): String? {
        val root = runCatching { LlmJson.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
        if ((root["promptFeedback"] as? JsonObject)?.containsKey("blockReason") == true) throw LlmError.Blocked()
        val candidate = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val text = ((candidate["content"] as? JsonObject)?.get("parts") as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { (it["thought"] as? JsonPrimitive)?.booleanOrNull != true }
            .mapNotNull { string(it, "text") }.joinToString("")
        if (text.isEmpty() && string(candidate, "finishReason") in BLOCKED) throw LlmError.Blocked()
        return text.takeIf { it.isNotEmpty() }
    }

    private companion object {
        val MINIMAL = Regex("gemini-3(\\.[0-6])?-flash")
        val LEVELS = Regex("gemini-[3-9]")
        val JSON = "application/json; charset=utf-8".toMediaType()
        val BLOCKED = setOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "RECITATION", "SPII")
        val NOT_CHAT = Regex("(?i)embedding|tts|image|audio|live|veo|imagen|robotics|computer-use|aqa|lyria")
    }
}
