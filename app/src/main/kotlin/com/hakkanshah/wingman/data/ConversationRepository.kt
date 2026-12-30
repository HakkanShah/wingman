package com.hakkanshah.wingman.data

import androidx.room.withTransaction
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.ai.UsageStore
import com.hakkanshah.wingman.core.capture.ConversationResolver
import com.hakkanshah.wingman.core.capture.ConversationSighting
import com.hakkanshah.wingman.core.capture.KnownConversation
import com.hakkanshah.wingman.core.capture.Media
import com.hakkanshah.wingman.core.capture.MessageMerger
import com.hakkanshah.wingman.core.capture.ParsedExport
import com.hakkanshah.wingman.core.capture.Resolution
import com.hakkanshah.wingman.core.capture.ScreenReading
import com.hakkanshah.wingman.core.capture.TimestampResolver
import com.hakkanshah.wingman.core.memory.LocalExtractor
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.MemoryItem
import com.hakkanshah.wingman.core.model.MemoryKind
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.core.privacy.SensitiveFilter
import com.hakkanshah.wingman.data.db.ConversationEntity
import com.hakkanshah.wingman.data.db.MemoryEntity
import com.hakkanshah.wingman.data.db.MessageEntity
import com.hakkanshah.wingman.data.db.WingmanDatabase
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class NotificationBatch(
    val platform: Platform,
    val packageName: String,
    val title: String,
    val externalKey: String?,
    val isGroup: Boolean,
    val messages: List<ChatMessage>,
)

sealed interface Located {
    data class Found(val id: Long, val captureEnabled: Boolean) : Located

    /** Several contacts share this name and the visible messages do not tell them apart. */
    data object Ambiguous : Located
}

class ConversationRepository(
    private val db: WingmanDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : UsageStore {
    /** One writer at a time, so a notification and a screen read cannot both insert the same message. */
    private val writer = Mutex()

    suspend fun warmUp() { db.messages().maxId(0) }

    suspend fun ingestScreen(reading: ScreenReading): Located = writer.withLock {
        val sighting = ConversationSighting(reading.platform, reading.title, null, reading.messages.map { it.text })
        val found = locate(sighting, reading.packageName, reading.isGroup, create = true)!!
        if (found is Located.Found && found.captureEnabled) store(found.id, TimestampResolver.resolve(reading.messages, clock(), zone()))
        found
    }

    suspend fun ingestNotification(batch: NotificationBatch): Located = writer.withLock {
        val sighting = ConversationSighting(batch.platform, batch.title, batch.externalKey, batch.messages.map { it.text })
        val found = locate(sighting, batch.packageName, batch.isGroup, create = true)!!
        if (found is Located.Found && found.captureEnabled) store(found.id, batch.messages.map { it.copy(text = Media.normalize(it.text)) })
        found
    }

    /** Which stored chat is on screen right now, without writing anything. */
    suspend fun identify(reading: ScreenReading): Long? {
        val sighting = ConversationSighting(reading.platform, reading.title, null, reading.messages.map { it.text })
        return (locate(sighting, reading.packageName, reading.isGroup, create = false) as? Located.Found)?.id
    }

    suspend fun import(conversationId: Long, export: ParsedExport, me: String): Int = writer.withLock {
        var added = 0
        db.withTransaction {
            // Monthly-sized chunks keep the alignment table small even for very long chats.
            export.toMessages(me, zone()).chunked(400).forEach { added += store(conversationId, it) }
        }
        added
    }

    /** Null only when [create] is false and the chat is unknown. */
    private suspend fun locate(s: ConversationSighting, pkg: String, group: Boolean, create: Boolean): Located? {
        val dao = db.conversations()
        val candidates = dao.candidates(s.platform, ConversationResolver.normalize(s.title), s.externalKey)
        val needTexts = candidates.size > 1 || s.externalKey != null
        val known = candidates.map { c ->
            KnownConversation(c.id, c.platform, c.externalKey, c.title, if (needTexts) db.messages().recent(c.id, 60).map { it.text } else emptyList())
        }
        return when (val r = ConversationResolver.resolve(s, known)) {
            is Resolution.Existing -> {
                val c = candidates.first { it.id == r.id }
                if (create && r.attachKey) s.externalKey?.let { dao.attachKey(c.id, it) }
                if (create && (c.title != s.title || group && !c.isGroup)) {
                    dao.get(c.id)?.let { dao.update(it.copy(title = s.title, normalizedTitle = ConversationResolver.normalize(s.title), isGroup = c.isGroup || group)) }
                }
                Located.Found(c.id, c.captureEnabled)
            }
            is Resolution.Ambiguous -> Located.Ambiguous
            Resolution.CreateNew -> if (!create) null else Located.Found(
                dao.insert(ConversationEntity(platform = s.platform, packageName = pkg, externalKey = s.externalKey, title = s.title, normalizedTitle = ConversationResolver.normalize(s.title), isGroup = group, lastMessageAt = clock())),
                captureEnabled = true,
            )
        }
    }

    private suspend fun store(id: Long, incoming: List<ChatMessage>): Int {
        val clean = incoming.mapNotNull { m -> SensitiveFilter.sanitize(m.text)?.trim()?.takeIf { it.isNotEmpty() }?.let { m.copy(text = it.take(4000)) } }
        if (clean.isEmpty()) return 0
        return db.withTransaction {
            val margin = 36L * 3_600_000
            val existing = db.messages().between(id, clean.minOf { it.timestamp } - margin, clean.maxOf { it.timestamp } + margin).map { it.toModel() }
            val result = MessageMerger.merge(existing, clean, zone())
            if (result.updates.isNotEmpty()) db.messages().update(result.updates.map { MessageEntity.of(id, it) })
            if (result.inserts.isNotEmpty()) {
                db.messages().insert(result.inserts.map { MessageEntity.of(id, it) })
                val title = db.conversations().get(id)?.title.orEmpty()
                addMemories(id, LocalExtractor.extract(result.inserts, title))
                db.conversations().refreshPreview(id)
            }
            result.inserts.size
        }
    }

    suspend fun addMemories(id: Long, items: List<MemoryItem>) {
        if (items.isNotEmpty()) db.memories().insert(items.map { MemoryEntity(conversationId = id, kind = it.kind, text = it.text, createdAt = it.createdAt, userEdited = it.userEdited) })
    }

    /** There is one portrait per chat, and one the user has corrected is theirs to keep. */
    suspend fun setVoice(id: Long, text: String) = db.withTransaction {
        db.memories().dropVoice(id)
        if (db.memories().voice(id) == null) addMemories(id, listOf(MemoryItem(kind = MemoryKind.VOICE, text = text, createdAt = clock())))
    }

    suspend fun addCorrection(id: Long, text: String) = addMemories(id, listOf(MemoryItem(kind = MemoryKind.CORRECTION, text = text, createdAt = clock(), userEdited = true)))

    suspend fun applyRetention(days: Int) {
        if (days <= 0) { writer.withLock { db.conversations().deleteEmpty() }; return }
        val before = clock() - days * 86_400_000L
        writer.withLock {
            db.withTransaction {
                db.messages().deleteBefore(before)
                db.memories().deleteBefore(before)
                db.feedback().deleteBefore(before)
                db.conversations().all().forEach { db.conversations().refreshPreview(it.id) }
                db.conversations().deleteEmpty()
            }
            db.usage().prune(today() - 30)
        }
    }

    suspend fun delete(id: Long) = writer.withLock { db.conversations().delete(id) }
    suspend fun deleteEverything() = writer.withLock { db.clearAllTables() }

    private fun today() = LocalDate.now(zone()).toEpochDay()
    fun usageDay() = today()
    override suspend fun usedToday(id: ProviderId): Int = db.usage().count(id.id, today()) ?: 0
    override suspend fun record(id: ProviderId) = db.withTransaction { db.usage().ensure(id.id, today()); db.usage().increment(id.id, today()) }
}
