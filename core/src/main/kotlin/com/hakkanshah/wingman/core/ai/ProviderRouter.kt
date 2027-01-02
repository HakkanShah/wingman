package com.hakkanshah.wingman.core.ai

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
 * consented to are ever contacted, and falling back can be turned off entirely. One that stays silent for a few
 * seconds is not waited out: the next one is asked as well.
 */
class ProviderRouter(
    private val providers: (ProviderId) -> LlmProvider,
    private val health: HealthTracker,
    private val usage: UsageStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val requestTimeoutMs: Long = 45_000,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    /** Providers that were overtaken by the next one, and when. */
    private val slow = ConcurrentHashMap<ProviderId, Long>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<RoutedAnswer<*>>>()

    /**
     * @param key identical concurrent requests share one network call.
     * @param background nobody waits for this answer. It never waits for a busy provider, and a limit it runs into does not
     *   hold up the replies, which are often smaller and may still fit.
     * @param wanted asked after waiting for a busy provider, right before the request is sent after all.
     * @param accept turns raw output into a value, or null if it is unusable, which counts as a failure.
     */
    suspend fun <T : Any> run(
        key: String,
        order: List<ProviderConfig>,
        request: LlmRequest,
        allowFallback: Boolean = true,
        background: Boolean = false,
        wanted: () -> Boolean = { true },
        onPartial: (String) -> Unit = {},
        accept: (String) -> T?,
    ): RoutedAnswer<T> {
        while (true) {
            val mine = CompletableDeferred<RoutedAnswer<*>>()
            val other = inFlight.putIfAbsent(key, mine)
            if (other == null) {
                try {
                    return patiently(order, request, allowFallback, background, wanted, onPartial, accept).also { mine.complete(it) }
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

    /**
     * A free plan is often full for a few seconds only. When no provider can answer and one names a time that
     * soon, this waits for it and asks that one again, once. Anything longer is for the caller to decide.
     */
    private suspend fun <T : Any> patiently(
        order: List<ProviderConfig>, request: LlmRequest, allowFallback: Boolean, background: Boolean, wanted: () -> Boolean, onPartial: (String) -> Unit, accept: (String) -> T?,
    ): RoutedAnswer<T> {
        try {
            return route(order, request, allowFallback, background, onPartial, accept)
        } catch (e: NoProviderException) {
            val busy = order.filter { it.usable }.let { if (allowFallback) it else it.take(1) }
                .filter { c -> health.of(c.id).let { it.rateLimited && !it.needsAttention && it.cooldownUntil - clock() in 1..SHORT_WAIT_MS } }
            if (background || busy.isEmpty()) throw e
            pause((busy.minOf { health.of(it.id).cooldownUntil } - clock()).coerceAtLeast(0) + 250)
            if (!wanted()) throw e
            return route(busy, request, allowFallback, background, onPartial, accept)
        }
    }

    private suspend fun <T : Any> route(
        order: List<ProviderConfig>, request: LlmRequest, allowFallback: Boolean, background: Boolean, onPartial: (String) -> Unit, accept: (String) -> T?,
    ): RoutedAnswer<T> {
        val usable = order.filter { it.usable }.let { if (allowFallback) it else it.take(1) }
        if (usable.isEmpty()) throw NoProviderException(NoProviderException.Kind.NOT_CONFIGURED, emptyList())
        val attempts = mutableListOf<Attempt>()
        var called = false
        var overLimit = 0
        val waiting = ArrayDeque(usable)

        /** The next provider that may be asked right now, or null. */
        suspend fun next(): ProviderConfig? {
            while (true) {
                val config = waiting.removeFirstOrNull() ?: return null
                val h = health.of(config.id)
                if (!h.available(clock())) attempts += Attempt(config.id, h.lastError ?: "Cooling down")
                else if (config.dailyLimit > 0 && usage.usedToday(config.id) >= config.dailyLimit) {
                    overLimit++
                    attempts += Attempt(config.id, "Your daily limit of ${config.dailyLimit} was reached.")
                } else return config
            }
        }

        coroutineScope {
            val events = Channel<Event<T>>(Channel.UNLIMITED)
            val running = LinkedHashSet<ProviderId>()
            // Only one of them is shown while it writes: the first to say anything.
            val speaking = AtomicReference<ProviderId?>(null)
            fun start(config: ProviderConfig) {
                called = true
                running += config.id
                launch {
                    events.send(try {
                        Event.Answer(config, withRetry(config, request, { if (speaking.compareAndSet(null, config.id) || speaking.get() == config.id) onPartial(it) }, accept))
                    } catch (e: LlmError) {
                        Event.Failed(config, e)
                    })
                }
                if (!background && waiting.isNotEmpty()) launch { delay(if (slow[config.id]?.let { clock() - it in 0..SLOW_FOR_MS } == true) IMPATIENT_MS else PATIENT_MS); events.send(Event.Quiet(config.id)) }
            }
            next()?.let(::start)
            while (running.isNotEmpty()) when (val e = events.receive()) {
                is Event.Answer -> {
                    coroutineContext.cancelChildren()
                    // Whoever was asked earlier and is still not done gets less time at the next request.
                    running.takeWhile { it != e.config.id }.forEach { slow[it] = clock() }
                    if (running.first() == e.config.id) slow -= e.config.id
                    health.success(e.config.id)
                    return@coroutineScope RoutedAnswer(e.value, e.config.id, e.config.model, attempts)
                }
                is Event.Failed -> {
                    if (!background || e.error !is LlmError.RateLimited) health.failure(e.config.id, e.error)
                    attempts += Attempt(e.config.id, e.error.message.orEmpty())
                    running -= e.config.id
                    speaking.compareAndSet(e.config.id, null)
                    if (running.isEmpty()) next()?.let(::start)
                }
                // Nothing yet from the one asked last. The next one gets its chance as well, and the first good answer wins.
                is Event.Quiet -> if (e.id == running.last() && speaking.get() == null) next()?.let(::start)
            }
            null
        }?.let { return it }
        val kind = when {
            called -> NoProviderException.Kind.ALL_FAILED
            overLimit == usable.size -> NoProviderException.Kind.DAILY_LIMIT
            usable.any { health.of(it.id).needsAttention } -> NoProviderException.Kind.ALL_FAILED
            else -> NoProviderException.Kind.COOLING_DOWN
        }
        throw NoProviderException(kind, attempts, usable.map { health.of(it.id).cooldownUntil }.filter { it > clock() }.minOrNull())
    }

    private sealed interface Event<out T> {
        class Answer<T>(val config: ProviderConfig, val value: T) : Event<T>
        class Failed(val config: ProviderConfig, val error: LlmError) : Event<Nothing>
        class Quiet(val id: ProviderId) : Event<Nothing>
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

    private companion object {
        const val MAX_TRIES = 2
        /** How long a provider may say nothing before the next one is asked as well. */
        const val PATIENT_MS = 3_500L
        const val IMPATIENT_MS = 1_200L
        const val SLOW_FOR_MS = 10 * 60_000L
        const val SHORT_WAIT_MS = 5_000L
    }
}
