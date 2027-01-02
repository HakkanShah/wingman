package com.hakkanshah.wingman.core.reply

import com.hakkanshah.wingman.core.memory.TextTokens
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class Suggestion(val kind: String, val text: String)

/** Turns whatever a model sent into clean suggestions. Small free models often ignore the format. */
object ReplyParser {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }
    private val thinking = Regex("""(?is)<think(?:ing)?>.*?(</think(?:ing)?>|$)""")
    private val streamed = Regex(""""text"\s*:\s*"((?:[^"\\]|\\.)*)"""")
    private val list = Regex(""""replies"\s*:\s*\[""")
    private val plain = Regex("""\G\s*,?\s*"((?:[^"\\]|\\.)*)"""")
    /** The model speaking for itself. Without these nothing is left, and the next provider gets its turn. */
    private val refusal = Regex("(?i)^(?:i['’]?m (?:really )?sorry,? but i (?:can|won)|(?:sorry, )?i (?:can['’]?t|cannot|can not|won['’]?t) (?:help|assist|comply|continue|provide|create|generate|write)\\b)")
    private val listItem = Regex("""^\s*(?:\d+[.)]|[-*•])\s+(.+)$""")
    private val preamble = Regex("""(?i)^(sure|certainly|of course|here (are|is|'s)|okay, here)\b.*[:!.]\s*$""")
    private val label = Regex("""(?i)^\**(natural|short|alternative|casual|reply|option)\s*\d*\**\s*[:\-–]\s*""")
    private val longDash = Regex("""\s*[—–]\s+|\s+[—–]\s*|(?<=\p{L})—(?=\p{L})""")
    private val leaks = Regex("""(?i)<<CHAT-|ghostwrite|system prompt|"replies"\s*:|\bUNCLEAR SENDER\b|^THEM \(|^USER:""")

    fun parse(raw: String): List<Suggestion> {
        val body = thinking.replace(raw, "").trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        if (body.isEmpty()) return emptyList()
        return finish(fromJson(body) ?: fromPartial(body).ifEmpty { fromText(body) })
    }

    /** Suggestions that are already complete in a response still being streamed. */
    fun partial(raw: String): List<Suggestion> = finish(fromPartial(thinking.replace(raw, "")))

    private fun fromJson(body: String): List<Suggestion>? {
        val start = body.indexOfFirst { it == '{' || it == '[' }
        val end = body.indexOfLast { it == '}' || it == ']' }
        if (start < 0 || end <= start) return null
        val root = runCatching { json.parseToJsonElement(body.substring(start, end + 1)) }.getOrNull() ?: return null
        val list = when (root) {
            is JsonArray -> root
            is JsonObject -> root["replies"] as? JsonArray ?: root["suggestions"] as? JsonArray ?: return null
            else -> return null
        }
        return list.mapIndexedNotNull { i, e -> entry(e, i) }.takeIf { it.isNotEmpty() }
    }

    private fun entry(e: JsonElement, i: Int): Suggestion? = when (e) {
        is JsonPrimitive -> e.contentOrNull?.let { Suggestion(KINDS.getOrElse(i) { "alternative" }, it) }
        is JsonObject -> ((e["text"] ?: e["reply"] ?: e["message"]) as? JsonPrimitive)?.contentOrNull
            ?.let { Suggestion((e["kind"] as? JsonPrimitive)?.contentOrNull ?: KINDS.getOrElse(i) { "alternative" }, it) }
        else -> null
    }

    private fun fromPartial(body: String): List<Suggestion> = (streamed.findAll(body).takeIf { it.any() } ?: list.find(body)?.let { plain.findAll(body, it.range.last + 1) }.orEmpty()).mapIndexedNotNull { i, m ->
        runCatching { (json.parseToJsonElement("\"${m.groupValues[1]}\"") as JsonPrimitive).contentOrNull }.getOrNull()
            ?.let { Suggestion(KINDS.getOrElse(i) { "alternative" }, it) }
    }.toList()

    private fun fromText(body: String): List<Suggestion> {
        // Broken JSON must never be shown as a reply.
        if (body.startsWith("{") || body.startsWith("[")) return emptyList()
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() && !preamble.matches(it) }
        val items = lines.mapNotNull { listItem.find(it)?.groupValues?.get(1) }
        val texts = items.ifEmpty { if (lines.size <= 3) lines else listOf(lines.joinToString("\n")) }
        return texts.mapIndexed { i, t -> Suggestion(KINDS.getOrElse(i) { "alternative" }, t) }
    }

    private fun finish(items: List<Suggestion>): List<Suggestion> {
        val out = mutableListOf<Suggestion>()
        for (s in items) {
            val text = tidy(s.text)
            if (text.isEmpty() || text.length > 2000 || leaks.containsMatchIn(text) || refusal.containsMatchIn(text)) continue
            if (out.any { similar(it.text, text) }) continue
            out += Suggestion(s.kind.lowercase().takeIf { it in KINDS } ?: KINDS.getOrElse(out.size) { "alternative" }, text)
            if (out.size == 3) break
        }
        return out
    }

    private fun tidy(s: String): String {
        // Nobody types a long dash in a chat, and models cannot stop doing it.
        var t = label.replace(s.trim(), "").trim().replace(longDash, ", ")
        for ((a, b) in listOf('"' to '"', '“' to '”', '\'' to '\'')) {
            if (t.length > 2 && t.first() == a && t.last() == b && t.count { it == a || it == b } == 2) t = t.substring(1, t.length - 1).trim()
        }
        return t
    }

    internal fun similar(a: String, b: String): Boolean {
        val x = TextTokens.words(a).toSet()
        val y = TextTokens.words(b).toSet()
        if (x.isEmpty() || y.isEmpty()) return a.trim() == b.trim()
        return x.intersect(y).size.toDouble() / x.union(y).size > 0.8
    }

    private val KINDS = listOf("natural", "short", "alternative")
}
