package com.hakkanshah.wingman.core.ai

/**
 * Extension point for local inference (Gemini Nano, LiteRT, llama.cpp). No engine ships today and
 * the UI says so; an implementation only has to report support and plug in as an [LlmProvider].
 */
interface OnDeviceEngine : LlmProvider {
    val name: String

    sealed interface Support {
        data object Ready : Support
        data class NeedsDownload(val bytes: Long) : Support
        data class Unsupported(val reason: String) : Support
    }

    suspend fun support(): Support
}
