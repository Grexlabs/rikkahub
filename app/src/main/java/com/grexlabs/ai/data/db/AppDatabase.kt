package com.grexlabs.ai.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import me.rerere.ai.core.TokenUsage
import com.grexlabs.ai.data.db.dao.ChatAttachmentDao
import com.grexlabs.ai.data.db.dao.ChatEpisodeDAO
import com.grexlabs.ai.data.db.dao.ConversationAttachmentRefDao
import com.grexlabs.ai.data.db.dao.EmbeddingCacheDAO
import com.grexlabs.ai.data.db.dao.UsageStatsDAO
import com.grexlabs.ai.data.db.entity.ChatAttachmentEntity
import com.grexlabs.ai.data.db.entity.ChatEpisodeEntity
import com.grexlabs.ai.data.db.entity.ConversationAttachmentRefEntity
import com.grexlabs.ai.data.db.entity.EmbeddingCacheEntity
import com.grexlabs.ai.data.db.entity.UsageStatsEntity
import com.grexlabs.ai.data.db.dao.ConversationDAO
import com.grexlabs.ai.data.db.dao.FavoriteDAO
import com.grexlabs.ai.data.db.dao.FolderDAO
import com.grexlabs.ai.data.db.dao.GenMediaDAO
import com.grexlabs.ai.data.db.dao.ManagedFileDAO
import com.grexlabs.ai.data.db.dao.MediaCreationDAO
import com.grexlabs.ai.data.db.dao.MemoryConsolidationDAO
import com.grexlabs.ai.data.db.dao.MemoryDAO
import com.grexlabs.ai.data.db.dao.MessageNodeDAO
import com.grexlabs.ai.data.db.dao.TranslationHistoryDAO
import com.grexlabs.ai.data.db.dao.UsageRecordDAO
import com.grexlabs.ai.data.db.dao.WorkspaceDAO
import com.grexlabs.ai.data.db.entity.ConversationEntity
import com.grexlabs.ai.data.db.entity.FavoriteEntity
import com.grexlabs.ai.data.db.entity.FolderEntity
import com.grexlabs.ai.data.db.entity.GenMediaEntity
import com.grexlabs.ai.data.db.entity.ManagedFileEntity
import com.grexlabs.ai.data.db.entity.MediaCreationNodeEntity
import com.grexlabs.ai.data.db.entity.MediaCreationRecordEntity
import com.grexlabs.ai.data.db.entity.MediaCreationSessionEntity
import com.grexlabs.ai.data.db.entity.MemoryConsolidationEntity
import com.grexlabs.ai.data.db.entity.MemoryFileEntity
import com.grexlabs.ai.data.db.entity.MessageNodeEntity
import com.grexlabs.ai.data.db.entity.TranslationHistoryEntity
import com.grexlabs.ai.data.db.entity.UsageRecordEntity
import com.grexlabs.ai.data.db.entity.WorkspaceEntity
import com.grexlabs.ai.data.db.migrations.Migration_16_17
import com.grexlabs.ai.data.db.migrations.Migration_22_23
import com.grexlabs.ai.data.db.migrations.Migration_28_29
import com.grexlabs.ai.data.db.migrations.Migration_8_9
import com.grexlabs.ai.utils.JsonInstant

@Database(
    entities = [
        ConversationEntity::class,
        MemoryFileEntity::class,
        MemoryConsolidationEntity::class,
        GenMediaEntity::class,
        MessageNodeEntity::class,
        ManagedFileEntity::class,
        FavoriteEntity::class,
        WorkspaceEntity::class,
        FolderEntity::class,
        MediaCreationSessionEntity::class,
        MediaCreationNodeEntity::class,
        MediaCreationRecordEntity::class,
        TranslationHistoryEntity::class,
        UsageRecordEntity::class,
        ChatEpisodeEntity::class,
        EmbeddingCacheEntity::class,
        UsageStatsEntity::class,
        ChatAttachmentEntity::class,
        ConversationAttachmentRefEntity::class,
    ],
    version = 35,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9, spec = Migration_8_9::class),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 16, to = 17, spec = Migration_16_17::class),
        AutoMigration(from = 17, to = 18),
        AutoMigration(from = 18, to = 19),
        AutoMigration(from = 19, to = 20),
        AutoMigration(from = 20, to = 21),
        AutoMigration(from = 21, to = 22),
        AutoMigration(from = 22, to = 23, spec = Migration_22_23::class),
        AutoMigration(from = 23, to = 24),
        AutoMigration(from = 24, to = 25),
        AutoMigration(from = 25, to = 26),
        AutoMigration(from = 26, to = 27),
        AutoMigration(from = 28, to = 29, spec = Migration_28_29::class),
        AutoMigration(from = 29, to = 30),
        AutoMigration(from = 31, to = 32),
        AutoMigration(from = 33, to = 34),
    ]
)
@TypeConverters(TokenUsageConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDAO

    abstract fun memoryDao(): MemoryDAO

    abstract fun memoryConsolidationDao(): MemoryConsolidationDAO

    abstract fun genMediaDao(): GenMediaDAO

    abstract fun messageNodeDao(): MessageNodeDAO

    abstract fun managedFileDao(): ManagedFileDAO

    abstract fun favoriteDao(): FavoriteDAO

    abstract fun workspaceDao(): WorkspaceDAO

    abstract fun folderDao(): FolderDAO

    abstract fun mediaCreationDao(): MediaCreationDAO

    abstract fun translationHistoryDao(): TranslationHistoryDAO

    abstract fun usageRecordDao(): UsageRecordDAO

    abstract fun chatEpisodeDao(): ChatEpisodeDAO

    abstract fun embeddingCacheDao(): EmbeddingCacheDAO

    abstract fun usageStatsDao(): UsageStatsDAO

    abstract fun chatAttachmentDao(): ChatAttachmentDao

    abstract fun conversationAttachmentRefDao(): ConversationAttachmentRefDao
}

object TokenUsageConverter {
    @TypeConverter
    fun fromTokenUsage(usage: TokenUsage?): String {
        return JsonInstant.encodeToString(usage)
    }

    @TypeConverter
    fun toTokenUsage(usage: String): TokenUsage? {
        return JsonInstant.decodeFromString(usage)
    }
}
