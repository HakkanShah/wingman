package com.hakkanshah.wingman.core.ai

import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal val LlmJson = Json { ignoreUnknownKeys = true; isLenient = true }

object HttpClients {
    /** No logging interceptor on purpose: requests carry private messages and API keys. */
    fun create(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
}

/** Streams the `data:` payloads of a server-sent-event response, or the whole body if it is not one. */
internal fun OkHttpClient.sse(request: Request, model: String): Flow<String> = callbackFlow {
    val call = newCall(request)
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { close(e.toLlmError()) }

        override fun onResponse(call: Call, response: Response) {
            try {
                response.use { r ->
                    if (!r.isSuccessful) throw httpError(r, model)
                    val source = r.body.source()
                    if (r.header("Content-Type").orEmpty().contains("event-stream")) {
                        while (true) {
                            val line = source.readUtf8Line() ?: break
                            if (!line.startsWith("data:")) continue
                            val data = line.substring(5).trim()
                            if (data == "[DONE]") break
                            if (data.isNotEmpty()) trySendBlocking(data).getOrThrow()
                        }
                    } else {
                        trySendBlocking(source.readUtf8()).getOrThrow()
                    }
                }
                close()
            } catch (e: IOException) {
                close(e.toLlmError())
            } catch (e: Exception) {
                close(e)
            }
        }
    })
    awaitClose { call.cancel() }
}

internal suspend fun OkHttpClient.fetch(request: Request, model: String): String = suspendCancellableCoroutine { cont ->
    val call = newCall(request)
    cont.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(e.toLlmError()) }

        override fun onResponse(call: Call, response: Response) {
            val result = runCatching { response.use { if (!it.isSuccessful) throw httpError(it, model); it.body.string() } }
            if (!cont.isActive) return
            result.fold({ cont.resume(it) }, { cont.resumeWithException(if (it is IOException) it.toLlmError() else it) })
        }
    })
}

internal fun IOException.toLlmError(): LlmError = when {
    this is InterruptedIOException || message == "timeout" -> LlmError.Timeout()
    else -> LlmError.Network()
}

internal fun httpError(response: Response, model: String): LlmError {
    val body = runCatching { response.peekBody(8_192).string() }.getOrDefault("")
    val detail = errorMessage(body)
    val lower = detail.lowercase()
    return when (response.code) {
        401 -> LlmError.InvalidKey()
        403 -> if ("model" in lower || "plan" in lower) LlmError.ModelUnavailable(model) else LlmError.InvalidKey()
        402 -> LlmError.RateLimited(null)
        404 -> LlmError.ModelUnavailable(model)
        408 -> LlmError.Timeout()
        413 -> LlmError.BadRequest("too large")
        429 -> LlmError.RateLimited(retryAfter(response, body))
        in 500..599 -> LlmError.Server(response.code)
        // Gemini reports a bad key as 400.
        400 -> when {
            "api key" in lower || "api_key" in lower -> LlmError.InvalidKey()
            "model" in lower && ("not found" in lower || "decommission" in lower || "not exist" in lower || "not a valid" in lower) -> LlmError.ModelUnavailable(model)
            else -> LlmError.BadRequest(detail.take(200))
        }
        else -> LlmError.Server(response.code)
    }
}

internal fun retryAfter(response: Response, body: String): Long? {
    response.header("retry-after")?.toDoubleOrNull()?.let { return (it * 1000).toLong() }
    // Gemini: "retryDelay": "17s"
    return Regex(""""retryDelay"\s*:\s*"([\d.]+)s"""").find(body)?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 1000).toLong() }
}

private fun errorMessage(body: String): String {
    val root = runCatching { LlmJson.parseToJsonElement(body) }.getOrNull()
    val obj = root as? JsonObject ?: return body.take(300)
    val err = obj["error"]
    return when (err) {
        is JsonObject -> (err["message"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        is JsonPrimitive -> err.contentOrNull.orEmpty()
        else -> body.take(300)
    }
}
