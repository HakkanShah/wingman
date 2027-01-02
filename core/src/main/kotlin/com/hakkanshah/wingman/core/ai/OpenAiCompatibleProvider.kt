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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Serves Groq, OpenRouter, Cloudflare Workers AI and any other chat-completions endpoint. */
class OpenAiCompatibleProvider(
    private val client: OkHttpClient,
    private val baseUrlOverride: String? = null,
) : LlmProvider {

    /** Models whose answer once did not fit the smaller limit. They get the full one from then on. */
    private val cutShort: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Models that turned the extra options down. Asking with them again would cost a round trip every time. */
    private val plain: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun stream(config: ProviderConfig, request: LlmRequest): Flow<String> {
        fun attempt(extras: Boolean) = client.sse(chatRequest(config, request, extras), config.model).mapNotNull { delta(it, config.model) }
        return flow {
            if (config.model in plain) return@flow emitAll(attempt(false))
            var retry = false; var refused = false
            emitAll(attempt(true).catch { e ->
                // Not every model accepts JSON mode or reasoning controls. Those arrive before any output.
                if (e is LlmError.BadRequest && e.detail != "too large") retry = true else throw e
                // An answer that was not proper JSON is bad luck, not a missing feature.
                if ("completion tokens" in e.detail) cutShort += config.model else refused = "generate JSON" !in e.detail && "json_validate" !in e.detail
            })
            if (retry) { emitAll(attempt(false)); if (refused) plain += config.model }
        }
    }

    override suspend fun models(config: ProviderConfig): List<String> {
        val base = baseUrl(config)
        val url = if (config.id == ProviderId.CLOUDFLARE) "${base.removeSuffix("/v1")}/models/search?per_page=100&task=Text%20Generation" else "$base/models"
        val body = client.fetch(request(url, config).get().build(), config.model)
        val root = LlmJson.parseToJsonElement(body)
        val list = (root as? JsonArray) ?: (root as? JsonObject)?.let { it["data"] as? JsonArray ?: it["result"] as? JsonArray } ?: return emptyList()
        return list.mapNotNull { it as? JsonObject }
            .filter { config.id != ProviderId.OPENROUTER || isFree(it) }
            .mapNotNull { m -> string(m, if (config.id == ProviderId.CLOUDFLARE) "name" else "id") }
            .filterNot { NOT_CHAT.containsMatchIn(it) }
            .sorted()
    }

    private fun isFree(m: JsonObject): Boolean {
        val price = m["pricing"] as? JsonObject
        val free = price != null && string(price, "prompt")?.toDoubleOrNull() == 0.0 && string(price, "completion")?.toDoubleOrNull() == 0.0
        return free || string(m, "id")?.endsWith(":free") == true
    }

    private fun baseUrl(c: ProviderConfig): String {
        val raw = baseUrlOverride ?: when (c.id) {
            ProviderId.GROQ -> "https://api.groq.com/openai/v1"
            ProviderId.OPENROUTER -> "https://openrouter.ai/api/v1"
            ProviderId.CLOUDFLARE -> "https://api.cloudflare.com/client/v4/accounts/${c.accountId.trim()}/ai/v1"
            else -> c.baseUrl.trim()
        }
        return raw.trimEnd('/').removeSuffix("/chat/completions")
    }

    private fun request(url: String, c: ProviderConfig): Request.Builder {
        val parsed = url.toHttpUrlOrNull() ?: throw LlmError.BadAddress("That address is not valid. It should look like https://example.com/v1")
        // Plain HTTP is for a model running on the user's own network, never for the open internet.
        if (!parsed.isHttps && !isLocalHost(parsed.host)) throw LlmError.BadAddress("Use an https address. Plain http only works for a server on your own network.")
        return Request.Builder().url(parsed).apply {
            if (c.apiKey.isNotBlank()) header("Authorization", "Bearer ${c.apiKey.trim()}")
            if (c.id == ProviderId.OPENROUTER) header("X-Title", "Wingman")
        }
    }

    private fun chatRequest(c: ProviderConfig, r: LlmRequest, extras: Boolean): Request {
        val body = buildJsonObject {
            put("model", c.model)
            put("stream", true)
            put("temperature", c.temperature ?: r.temperature)
            put("max_tokens", if (extras) limit(c, r) else r.maxTokens)
            putJsonArray("messages") {
                r.messages.forEach { m ->
                    addJsonObject {
                        put("role", if (m.role == PromptMessage.Role.SYSTEM) "system" else "user")
                        put("content", m.text)
                    }
                }
            }
            if (extras) {
                if (r.json) putJsonObject("response_format") { put("type", "json_object") }
                when (c.id) {
                    // Replies need little deliberation, and reasoning tokens count against free limits.
                    ProviderId.GROQ -> if ("gpt-oss" in c.model) put("reasoning_effort", "low") else if ("qwen3" in c.model) put("reasoning_effort", "none")
                    ProviderId.OPENROUTER -> {
                        putJsonObject("reasoning") { put("effort", "minimal"); put("exclude", true) }
                        // Of the companies that run a model, the one that starts answering first.
                        putJsonObject("provider") { put("sort", "latency") }
                    }
                    // These think at length before the first word unless told not to.
                    ProviderId.CLOUDFLARE -> if ("gemma-4" in c.model || "qwen3" in c.model) putJsonObject("chat_template_kwargs") { put("enable_thinking", false) }
                    else -> Unit
                }
            }
        }
        return request("${baseUrl(c)}/chat/completions", c).post(body.toString().toRequestBody(JSON)).build()
    }

    /**
     * Groq appears to set this whole number aside from the tokens allowed per minute, used or not. With little effort
     * gpt-oss thinks briefly, so asking for what three replies need leaves room for the next request.
     * Other models may think at length whatever they are told, and keep the full limit.
     */
    private fun limit(c: ProviderConfig, r: LlmRequest): Int {
        val answer = r.answerTokens ?: return r.maxTokens
        // Qwen 3 is told not to think at all.
        val thinking = if (c.id != ProviderId.GROQ) return r.maxTokens else if ("gpt-oss" in c.model) THINKING else if ("qwen3" in c.model) 200 else return r.maxTokens
        val fitted = (answer + thinking).coerceAtMost(MOST)
        return if (c.model in cutShort) maxOf(fitted, r.maxTokens) else fitted
    }

    private fun delta(data: String, model: String): String? {
        val root = runCatching { LlmJson.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
        (root["error"] as? JsonObject)?.let { e ->
            throw when (val code = string(e, "code")?.toIntOrNull()) {
                429 -> LlmError.RateLimited(null)
                401 -> LlmError.InvalidKey()
                else -> LlmError.Server(code ?: 500)
            }
        }
        val choice = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        if (string(choice, "finish_reason") == "content_filter") throw LlmError.Blocked()
        if (string(choice, "finish_reason") == "length") cutShort += model
        val part = choice["delta"] as? JsonObject ?: choice["message"] as? JsonObject ?: return null
        return string(part, "content")?.takeIf { it.isNotEmpty() }
    }

    private companion object {
        /** Room for the thinking of gpt-oss at low effort, on the generous side. */
        const val THINKING = 600
        const val MOST = 3000
        val JSON = "application/json; charset=utf-8".toMediaType()
        val NOT_CHAT = Regex("(?i)whisper|tts|orpheus|embed|guard|safeguard|moderation|rerank|playai")
    }
}

internal fun string(o: JsonObject, key: String): String? = (o[key] as? JsonPrimitive)?.contentOrNull

/** Loopback, private IPv4 ranges, and names that only resolve on a home network. */
fun isLocalHost(host: String): Boolean {
    if (host == "localhost" || host == "::1" || host.endsWith(".local") || host.endsWith(".lan")) return true
    val p = host.split('.').map { it.toIntOrNull() ?: return false }
    if (p.size != 4) return false
    return p[0] == 127 || p[0] == 10 || p[0] == 192 && p[1] == 168 || p[0] == 172 && p[1] in 16..31
}
