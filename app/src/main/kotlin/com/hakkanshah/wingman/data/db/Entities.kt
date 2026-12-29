package com.hakkanshah.wingman.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hakkanshah.wingman.core.model.ChatMessage
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.MemoryItem
import com.hakkanshah.wingman.core.model.MemoryKind
import com.hakkanshah.wingman.core.model.MessageSource
import com.hakkanshah.wingman.core.model.Platform

@Entity(tableName = "conversations", indices = [Index("platform", "normalizedTitle"), Index("platform", "externalKey", unique = true)])
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platform: Platform,
    val packageName: String,
    val externalKey: String?,
    val title: String,
    val normalizedTitle: String,
    val isGroup: Boolean,
    val captureEnabled: Boolean = true,
    /** Standing instruction the user wrote for this chat. */
    val preferences: String? = null,
    val tone: String? = null,
    val summary: String? = null,
    /** Highest message id already folded into [summary]. */
    val summarizedTo: Long = 0,
    val lastMessageAt: Long = 0,
    val preview: String = "",
)

@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(ConversationEntity::class, ["id"], ["conversationId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("conversationId", "timestamp")],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val text: String,
    val direction: Direction,
    val sender: String?,
    val timestamp: Long,
    val timestampExact: Boolean,
    val source: MessageSource,
) {
    fun toModel() = ChatMessage(id, text, direction, sender, timestamp, timestampExact, source)

    companion object {
        fun of(conversationId: Long, m: ChatMessage) =
            MessageEntity(m.id, conversationId, m.text, m.direction, m.sender, m.timestamp, m.timestampExact, m.source)
    }
}

/** External-content index: Room keeps it in step with `messages` through triggers. */
@Fts4(contentEntity = MessageEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "messages_fts")
data class MessageFts(val text: String)

@Entity(
    tableName = "memories",
    foreignKeys = [ForeignKey(ConversationEntity::class, ["id"], ["conversationId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("conversationId", "text", unique = true)],
)
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val kind: MemoryKind,
    val text: String,
    val createdAt: Long,
    val userEdited: Boolean = false,
) {
    fun toModel() = MemoryItem(id, kind, text, createdAt, userEdited)
}

/** What the user did with a suggestion. Edited texts show what they would really have written. */
@Entity(
    tableName = "feedback",
    foreignKeys = [ForeignKey(ConversationEntity::class, ["id"], ["conversationId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("conversationId")],
)
data class FeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val suggested: String,
    val used: String,
    val at: Long,
)

@Entity(tableName = "usage", primaryKeys = ["provider", "day"])
data class UsageEntity(val provider: String, val day: Long, val count: Int)
