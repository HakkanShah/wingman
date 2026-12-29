package com.hakkanshah.wingman.core.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ProviderHealth(
    val consecutiveFailures: Int = 0,
    val cooldownUntil: Long = 0,
    val lastError: String? = null,
    val lastSuccessAt: Long = 0,
    val rateLimited: Boolean = false,
    /** A rejected key stays rejected until the user changes the settings. */
    val needsAttention: Boolean = false,
) {
    fun available(now: Long) = !needsAttention && now >= cooldownUntil
}

/** Remembers which providers are struggling so the router stops hammering them. */
class HealthTracker(private val clock: () -> Long = System::currentTimeMillis) {
    private val state = MutableStateFlow<Map<ProviderId, ProviderHealth>>(emptyMap())
    val health: StateFlow<Map<ProviderId, ProviderHealth>> = state.asStateFlow()

    fun of(id: ProviderId): ProviderHealth = state.value[id] ?: ProviderHealth()

    fun success(id: ProviderId) = state.update { it + (id to ProviderHealth(lastSuccessAt = clock())) }

    /** Call after the user edits a provider. */
    fun reset(id: ProviderId) = state.update { it - id }

    fun failure(id: ProviderId, error: LlmError) = state.update { map ->
        val old = map[id] ?: ProviderHealth()
        val n = old.consecutiveFailures + 1
        val pause = when (error) {
            is LlmError.RateLimited -> (error.retryAfterMs ?: backoff(30_000, n, 15 * 60_000L)).coerceAtMost(24 * 3_600_000L)
            is LlmError.Server, is LlmError.Timeout -> backoff(10_000, n, 5 * 60_000L)
            // Being offline or getting one odd answer says nothing about the provider itself.
            else -> 0L
        }
        map + (id to old.copy(
            consecutiveFailures = n,
            cooldownUntil = clock() + pause,
            lastError = error.message,
            rateLimited = error is LlmError.RateLimited,
            needsAttention = error is LlmError.InvalidKey || error is LlmError.ModelUnavailable || error is LlmError.BadAddress,
        ))
    }

    private fun backoff(base: Long, n: Int, cap: Long) = (base shl (n - 1).coerceIn(0, 10)).coerceAtMost(cap)
}
