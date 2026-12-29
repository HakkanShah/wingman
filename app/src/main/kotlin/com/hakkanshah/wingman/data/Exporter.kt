package com.hakkanshah.wingman.data

import com.hakkanshah.wingman.data.db.ConversationEntity
import com.hakkanshah.wingman.data.db.WingmanDatabase
import java.io.OutputStream
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Writes stored chats as readable JSON. API keys are never part of an export. */
class Exporter(private val db: WingmanDatabase) {
    /** One conversation at a time, so a large history never sits in memory all at once. */
    suspend fun export(out: OutputStream, only: Long? = null) = withContext(Dispatchers.IO) {
        val chats = if (only == null) db.conversations().all() else listOfNotNull(db.conversations().get(only))
        out.bufferedWriter().use { w ->
            w.write("{\"app\":\"Wingman\",\"exportedAt\":\"${Instant.now()}\",\"conversations\":[")
            chats.forEachIndexed { i, c -> if (i > 0) w.write(","); w.write(json(c).toString()) }
            w.write("]}")
        }
    }

    private suspend fun json(c: ConversationEntity): JsonObject {
        val messages = db.messages().allOf(c.id)
        val memories = db.memories().of(c.id)
        return buildJsonObject {
            put("title", c.title); put("platform", c.platform.id); put("group", c.isGroup); put("summary", c.summary); put("preferences", c.preferences)
            put("messages", buildJsonArray {
                messages.forEach { m -> add(buildJsonObject {
                    put("at", Instant.ofEpochMilli(m.timestamp).toString()); put("timeIsExact", m.timestampExact)
                    put("direction", m.direction.name.lowercase()); put("sender", m.sender); put("source", m.source.name.lowercase()); put("text", m.text)
                }) }
            })
            putJsonArray("memories") { memories.forEach { m -> add(buildJsonObject { put("kind", m.kind.name.lowercase()); put("text", m.text) }) } }
        }
    }
}
