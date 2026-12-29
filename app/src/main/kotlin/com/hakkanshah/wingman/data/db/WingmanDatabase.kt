package com.hakkanshah.wingman.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ConversationEntity::class, MessageEntity::class, MessageFts::class, MemoryEntity::class, FeedbackEntity::class, UsageEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class WingmanDatabase : RoomDatabase() {
    abstract fun conversations(): ConversationDao
    abstract fun messages(): MessageDao
    abstract fun memories(): MemoryDao
    abstract fun feedback(): FeedbackDao
    abstract fun usage(): UsageDao
}
