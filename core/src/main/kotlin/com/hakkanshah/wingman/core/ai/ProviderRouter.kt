package com.hakkanshah.wingman.core.ai

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

interface UsageStore {
    suspend fun usedToday(id: ProviderId): Int
    suspend fun record(id: ProviderId)
}

data class RoutedAnswer<T>(val value: T, val provider: ProviderId, val model: String, val skipped: List<Attempt>)
data class Attempt(val provider: ProviderId, val reason: String)

class NoProviderException(val kind: Kind, val attempts: List<Attempt>, val retryAt: Long? = null) : Exception(kind.name) {
    enum class Kind { NOT_CONFIGURED, DAILY_LIMIT, COOLING_DOWN, ALL_FAILED }
}

/**
 * Tries the user's providers in the user's order. Only providers the user configured, enabled and
 * consented to are ever contacted, and falling back can be turned off entirely.
 */
class ProviderRouter(
    private val providers: (ProviderId) -> LlmProvider,
    private val health: HealthTracker,
    private val usage: UsageStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val requestTimeoutMs: Long = 45_000,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<RoutedAnswer<*>>>()

    /**
     * @param key identical concurrent requests share one network call.
     * @param accept turns raw output into a value, or null if it is unusable, which counts as a failure.
     */
    suspend fun <T : Any> run(
        key: String,
        order: List<ProviderConfig>,
        request: LlmRequest,
        allowFallback: Boolean = true,
        onPartial: (String) -> Unit = {},
        accept: (String) -> T?,
    ): RoutedAnswer<T> {
        while (true) {
            val mine = CompletableDeferred<RoutedAnswer<*>>()
            val other = inFlight.putIfAbsent(key, mine)
            if (other == null) {
                try {
                    return route(order, request, allowFallback, onPartial, accept).also { mine.complete(it) }
                } catch (e: Throwable) {
                    mine.completeExceptionally(if (e is CancellationException) LeaderGone() else e)
                    throw e
                } finally {
                    inFlight.remove(key, mine)
                }
            }
            try {
                @Suppress("UNCHECKED_CAST") // Same key implies the same request and result type.
                return other.await() as RoutedAnswer<T>
            } catch (_: LeaderGone) {
                // The caller doing the work was cancelled. Take over.
            }
        }
    }

    private class LeaderGone : Exception()

    private suspend fun <T : Any> route(
        order: List<ProviderConfig>, request: LlmRequest, allowFallback: Boolean, onPartial: (String) -> Unit, accept: (String) -> T?,
    ): RoutedAnswer<T> {
        val usable = order.filter { it.usable }.let { if (allowFallback) it else it.take(1) }
        if (usable.isEmpty()) throw NoProviderException(NoProviderException.Kind.NOT_CONFIGURED, emptyList())
        val attempts = mutableListOf<Attempt>()
        var called = false
        var overLimit = 0
        for (config in usable) {
            val h = health.of(config.id)
            if (!h.available(clock())) {
                attempts += Attempt(config.id, h.lastError ?: "Cooling down")
                continue
            }
            if (config.dailyLimit > 0 && usage.usedToday(config.id) >= config.dailyLimit) {
                overLimit++
                attempts += Attempt(config.id, "Your daily limit of ${config.dailyLimit} was reached.")
                continue
            }
            called = true
            try {
                val value = withRetry(config, request, onPartial, accept)
                health.success(config.id)
                return RoutedAnswer(value, config.id, config.model, attempts)
            } catch (e: LlmError) {
                health.failure(config.id, e)
                attempts += Attempt(config.id, e.message.orEmpty())
            }
        }
        val kind = when {
            called -> NoProviderException.Kind.ALL_FAILED
            overLimit == usable.size -> NoProviderException.Kind.DAILY_LIMIT
            usable.any { health.of(it.id).needsAttention } -> NoProviderException.Kind.ALL_FAILED
            else -> NoProviderException.Kind.COOLING_DOWN
        }
        throw NoProviderException(kind, attempts, usable.map { health.of(it.id).cooldownUntil }.filter { it > clock() }.minOrNull())
    }

    private suspend fun <T : Any> withRetry(config: ProviderConfig, request: LlmRequest, onPartial: (String) -> Unit, accept: (String) -> T?): T {
        var last: LlmError? = null
        repeat(MAX_TRIES) { n ->
            if (n > 0) {
                pause(600L shl (n - 1))
                // A retry is a real request, so it must respect the user's cap too.
                if (config.dailyLimit > 0 && usage.usedToday(config.id) >= config.dailyLimit) throw last!!
            }
            usage.record(config.id)
            val text = StringBuilder()
            try {
                withTimeout(requestTimeoutMs) {
                    providers(config.id).stream(config, request).collect { text.append(it); onPartial(text.toString()) }
                }
                return accept(text.toString()) ?: throw LlmError.Unusable()
            } catch (_: TimeoutCancellationException) {
                throw LlmError.Timeout()
            } catch (e: LlmError) {
                if (e !is LlmError.Server && e !is LlmError.Network) throw e
                last = e
            }
        }
        throw last!!
    }

    private companion object { const val MAX_TRIES = 2 }
}
