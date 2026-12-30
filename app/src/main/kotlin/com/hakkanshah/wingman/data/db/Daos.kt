package com.hakkanshah.wingman.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.hakkanshah.wingman.core.model.MessageSource
import com.hakkanshah.wingman.core.model.Platform
import kotlinx.coroutines.flow.Flow

data class ConversationRow(
    val id: Long,
    val platform: Platform,
    val title: String,
    val isGroup: Boolean,
    val captureEnabled: Boolean,
    val preview: String,
    val lastMessageAt: Long,
    val messageCount: Int,
)

@Dao
interface ConversationDao {
    @Insert suspend fun insert(c: ConversationEntity): Long
    @Update suspend fun update(c: ConversationEntity)

    @Query("SELECT * FROM conversations WHERE id = :id") suspend fun get(id: Long): ConversationEntity?
    @Query("SELECT * FROM conversations WHERE id = :id") fun observe(id: Long): Flow<ConversationEntity?>
    @Query("SELECT * FROM conversations WHERE platform = :platform AND (normalizedTitle = :title OR (:key IS NOT NULL AND externalKey = :key))")
    suspend fun candidates(platform: Platform, title: String, key: String?): List<ConversationEntity>

    @Query(
        """SELECT c.id, c.platform, c.title, c.isGroup, c.captureEnabled, c.preview, c.lastMessageAt,
           (SELECT COUNT(*) FROM messages m WHERE m.conversationId = c.id) AS messageCount
           FROM conversations c WHERE (:platform IS NULL OR c.platform = :platform)
           AND (:query = '' OR c.title LIKE '%' || :query || '%' ESCAPE '\' OR c.preview LIKE '%' || :query || '%' ESCAPE '\')
           ORDER BY c.lastMessageAt DESC LIMIT :limit""",
    )
    fun list(query: String, platform: Platform?, limit: Int): Flow<List<ConversationRow>>

    @Query("UPDATE conversations SET externalKey = :key WHERE id = :id") suspend fun attachKey(id: Long, key: String)
    @Query("UPDATE conversations SET captureEnabled = :on WHERE id = :id") suspend fun setCapture(id: Long, on: Boolean)
    @Query("UPDATE conversations SET preferences = :text WHERE id = :id") suspend fun setPreferences(id: Long, text: String?)
    @Query("UPDATE conversations SET tone = :tone WHERE id = :id") suspend fun setTone(id: Long, tone: String?)
    @Query("UPDATE conversations SET summary = :summary, summarizedTo = :upTo WHERE id = :id") suspend fun setSummary(id: Long, summary: String?, upTo: Long)
    @Query(
        """UPDATE conversations SET
           preview = COALESCE((SELECT text FROM messages WHERE conversationId = :id ORDER BY timestamp DESC, id DESC LIMIT 1), ''),
           lastMessageAt = COALESCE((SELECT MAX(timestamp) FROM messages WHERE conversationId = :id), lastMessageAt)
           WHERE id = :id""",
    )
    suspend fun refreshPreview(id: Long)
    @Query("DELETE FROM conversations WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM conversations") suspend fun all(): List<ConversationEntity>
    @Query("DELETE FROM conversations WHERE captureEnabled = 1 AND preferences IS NULL AND NOT EXISTS (SELECT 1 FROM messages WHERE conversationId = conversations.id) AND NOT EXISTS (SELECT 1 FROM memories WHERE conversationId = conversations.id)")
    suspend fun deleteEmpty()
}

@Dao
interface MessageDao {
    @Insert suspend fun insert(items: List<MessageEntity>)
    @Update suspend fun update(items: List<MessageEntity>)

    @Query("SELECT * FROM (SELECT * FROM messages WHERE conversationId = :id ORDER BY timestamp DESC, id DESC LIMIT :limit) ORDER BY timestamp, id")
    suspend fun recent(id: Long, limit: Int): List<MessageEntity>

    @Query("SELECT * FROM (SELECT * FROM messages WHERE conversationId = :id ORDER BY timestamp DESC, id DESC LIMIT :limit) ORDER BY timestamp, id")
    fun observeRecent(id: Long, limit: Int): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :id AND timestamp BETWEEN :from AND :to ORDER BY timestamp, id LIMIT 2000")
    suspend fun between(id: Long, from: Long, to: Long): List<MessageEntity>

    @Query("SELECT m.* FROM messages m JOIN messages_fts f ON m.id = f.rowid WHERE messages_fts MATCH :query AND m.conversationId = :id ORDER BY m.timestamp DESC LIMIT :limit")
    suspend fun search(id: Long, query: String, limit: Int): List<MessageEntity>

    @Query("SELECT * FROM (SELECT * FROM messages WHERE conversationId = :id AND direction = 'OUTGOING' ORDER BY timestamp DESC LIMIT :limit) ORDER BY timestamp")
    suspend fun outgoing(id: Long, limit: Int): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE direction = 'OUTGOING' ORDER BY timestamp DESC LIMIT :limit") suspend fun outgoingAnywhere(limit: Int): List<MessageEntity>
    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :id AND direction = 'OUTGOING'") suspend fun outgoingCount(id: Long): Int
    @Query("SELECT DISTINCT source FROM messages WHERE conversationId = :id") suspend fun sources(id: Long): List<MessageSource>
    @Query("SELECT DISTINCT source FROM messages WHERE conversationId = :id") fun observeSources(id: Long): Flow<List<MessageSource>>
    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :id") fun observeCount(id: Long): Flow<Int>
    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :id AND id > :after") suspend fun countAfter(id: Long, after: Long): Int
    @Query("SELECT * FROM (SELECT * FROM messages WHERE conversationId = :id AND id > :after ORDER BY timestamp DESC, id DESC LIMIT :limit) ORDER BY timestamp, id") suspend fun newestAfter(id: Long, after: Long, limit: Int): List<MessageEntity>
    @Query("SELECT MAX(id) FROM messages WHERE conversationId = :id") suspend fun maxId(id: Long): Long?
    @Query("DELETE FROM messages WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM messages WHERE timestamp < :before") suspend fun deleteBefore(before: Long): Int
    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY timestamp, id") suspend fun allOf(id: Long): List<MessageEntity>
}

@Dao
interface MemoryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(items: List<MemoryEntity>)
    @Query("SELECT * FROM memories WHERE conversationId = :id ORDER BY createdAt DESC LIMIT 400") suspend fun of(id: Long): List<MemoryEntity>
    @Query("SELECT * FROM memories WHERE conversationId = :id ORDER BY createdAt DESC") fun observe(id: Long): Flow<List<MemoryEntity>>
    @Query("UPDATE OR REPLACE memories SET text = :text, userEdited = 1 WHERE id = :id") suspend fun edit(id: Long, text: String)
    @Query("DELETE FROM memories WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM memories WHERE conversationId = :id AND kind = 'VOICE' ORDER BY createdAt DESC LIMIT 1") suspend fun voice(id: Long): MemoryEntity?
    @Query("DELETE FROM memories WHERE conversationId = :id AND kind = 'VOICE' AND userEdited = 0") suspend fun dropVoice(id: Long)
    @Query("DELETE FROM memories WHERE createdAt < :before AND userEdited = 0") suspend fun deleteBefore(before: Long)
}

@Dao
interface FeedbackDao {
    @Insert suspend fun insert(f: FeedbackEntity)
    @Query("SELECT * FROM feedback WHERE conversationId = :id ORDER BY at DESC LIMIT :limit") suspend fun recent(id: Long, limit: Int): List<FeedbackEntity>
    /** What Wingman wrote, over all chats. */
    @Query("SELECT * FROM feedback ORDER BY at DESC LIMIT 1000") suspend fun written(): List<FeedbackEntity>
    @Query("DELETE FROM feedback WHERE at < :before") suspend fun deleteBefore(before: Long)
}

@Dao
interface UsageDao {
    @Query("SELECT count FROM usage WHERE provider = :provider AND day = :day") suspend fun count(provider: String, day: Long): Int?
    @Query("SELECT * FROM usage WHERE day = :day") fun observe(day: Long): Flow<List<UsageEntity>>
    @Query("INSERT OR IGNORE INTO usage(provider, day, count) VALUES(:provider, :day, 0)") suspend fun ensure(provider: String, day: Long)
    @Query("UPDATE usage SET count = count + 1 WHERE provider = :provider AND day = :day") suspend fun increment(provider: String, day: Long)
    @Query("DELETE FROM usage WHERE day < :before") suspend fun prune(before: Long)
}
