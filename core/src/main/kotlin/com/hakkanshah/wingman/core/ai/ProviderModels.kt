package com.hakkanshah.wingman.core.ai

import com.hakkanshah.wingman.core.context.PromptMessage
import kotlinx.coroutines.flow.Flow

/**
 * Default models are starting points only. Providers retire models often, so the app lists live
 * models from each provider and lets the user pick or type any identifier.
 */
enum class ProviderId(
    val id: String,
    val label: String,
    val defaultModel: String,
    val keyPage: String,
    val dataNote: String,
) {
    GROQ(
        "groq", "Groq", "qwen/qwen3.8-27b", "https://console.groq.com/keys",
        "Messages are processed on Groq's servers. Check Groq's data controls for current retention settings.",
    ),
    GEMINI(
        "gemini", "Google Gemini", "gemini-3.5-flash-lite", "https://aistudio.google.com/apikey",
        "On the free tier Google may use what you send, and the replies, to improve its products, and people may review it. Avoid it for sensitive chats.",
    ),
    OPENROUTER(
        "openrouter", "OpenRouter", "openrouter/free", "https://openrouter.ai/settings/keys",
        "OpenRouter passes messages on to other companies. Many free models log what they receive or train on it.",
    ),
    CLOUDFLARE(
        "cloudflare", "Cloudflare Workers AI", "@cf/google/gemma-4-26b-a4b-it", "https://dash.cloudflare.com/profile/api-tokens",
        "Cloudflare states that it does not train on or keep the content of standard Workers AI requests.",
    ),
    CUSTOM(
        "custom", "Custom endpoint", "", "",
        "Messages go to the address you enter. What happens to them is up to whoever runs that server.",
    ),
    ;

    /**
     * The model to use for one that was saved earlier. Whoever still has the former default gets the new one, once:
     * what is saved after that carries the present [ERA] and stays as it is, whichever it is.
     */
    fun settled(model: String, era: Int): String = if (era < ERA && this == GROQ && model == "openai/gpt-oss-120b") defaultModel else model

    companion object {
        /** Goes up when a default model changes. */
        const val ERA = 1

        fun fromId(id: String): ProviderId? = entries.firstOrNull { it.id == id }
    }
}

data class ProviderConfig(
    val id: ProviderId,
    val enabled: Boolean = false,
    val apiKey: String = "",
    val model: String = id.defaultModel,
    val accountId: String = "",
    val baseUrl: String = "",
    val temperature: Double? = null,
    /** The user has read this provider's data note and agreed to send it chat content. */
    val consented: Boolean = false,
    /** 0 means no limit. */
    val dailyLimit: Int = 0,
    /** Every key the user keeps for this provider, the one in use included. */
    val keys: List<SavedKey> = emptyList(),
) {
    val complete: Boolean
        get() = model.isNotBlank() && when (id) {
            ProviderId.CUSTOM -> baseUrl.isNotBlank()
            ProviderId.CLOUDFLARE -> apiKey.isNotBlank() && accountId.isNotBlank()
            else -> apiKey.isNotBlank()
        }
    val usable: Boolean get() = enabled && complete && consented

    /** Keeps the credential out of logs, crash reports and debugger output. */
    override fun toString() = "ProviderConfig(${id.id}, model=$model, enabled=$enabled)"
}

data class LlmRequest(
    val messages: List<PromptMessage>,
    /** Some models spend part of this on thinking, so a tight limit cuts off the third reply. */
    val maxTokens: Int = 1500,
    /** What the answer itself should need, without thinking. Lets a provider that counts [maxTokens] up front ask for less. */
    val answerTokens: Int? = null,
    val temperature: Double = 0.6,
    val json: Boolean = true,
)

sealed class LlmError(message: String) : Exception(message) {
    class InvalidKey : LlmError("The provider rejected this API key.")
    class RateLimited(val retryAfterMs: Long?) : LlmError("The provider's rate limit was reached.")
    class ModelUnavailable(model: String) : LlmError("The model \"$model\" is not available on this account. Pick another one.")
    class Timeout : LlmError("The provider took too long to answer.")
    class Network : LlmError("Could not reach the provider. Check your connection.")
    class Server(val code: Int) : LlmError("The provider had a problem (error $code).")
    class BadRequest(val detail: String) : LlmError("The provider refused the request.")
    class BadAddress(message: String) : LlmError(message)
    class Blocked : LlmError("The provider declined to answer this conversation.")
    class Unusable : LlmError("The model's answer could not be turned into replies.")
}

interface LlmProvider {
    /** Emits text deltas. Fails with [LlmError]. Cancelling collection aborts the HTTP call. */
    fun stream(config: ProviderConfig, request: LlmRequest): Flow<String>
    suspend fun models(config: ProviderConfig): List<String>
}
