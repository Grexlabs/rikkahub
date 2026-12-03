package com.grexlabs.ai.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.grexlabs.ai.data.db.entity.ChatAttachmentEntity
import com.grexlabs.ai.data.db.entity.ChatEpisodeEntity
import com.grexlabs.ai.data.db.entity.ConversationAttachmentRefEntity
import com.grexlabs.ai.data.db.entity.EmbeddingCacheEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatEpisodeDAO {
    @Query("SELECT * FROM ChatEpisodeEntity WHERE assistant_id = :assistantId ORDER BY end_time DESC")
    suspend fun getEpisodesOfAssistant(assistantId: String): List<ChatEpisodeEntity>

    @Query("SELECT * FROM ChatEpisodeEntity WHERE assistant_id = :assistantId ORDER BY end_time DESC LIMIT :limit")
    suspend fun getEpisodesOfAssistantLimited(assistantId: String, limit: Int): List<ChatEpisodeEntity>

    @Query("SELECT * FROM ChatEpisodeEntity WHERE assistant_id = :assistantId ORDER BY end_time DESC")
    fun getEpisodesOfAssistantFlow(assistantId: String): Flow<List<ChatEpisodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisode(episode: ChatEpisodeEntity): Long

    @Query("DELETE FROM ChatEpisodeEntity WHERE id = :id")
    suspend fun deleteEpisode(id: Int)

    @Query("DELETE FROM ChatEpisodeEntity WHERE assistant_id = :assistantId")
    suspend fun deleteEpisodesOfAssistant(assistantId: String)

    @Query(
        """
        SELECT id FROM ChatEpisodeEntity
        WHERE assistant_id = :assistantId
          AND (conversation_id IS NULL OR TRIM(conversation_id) = '')
          AND start_time = :conversationStartTime
        """
    )
    suspend fun getLegacyEpisodeIdsForConversation(
        assistantId: String,
        conversationStartTime: Long,
    ): List<Int>

    @Query("SELECT COUNT(*) FROM ChatEpisodeEntity")
    suspend fun getCount(): Int

    @Query("SELECT COUNT(*) FROM ChatEpisodeEntity")
    fun getCountFlow(): Flow<Int>

    @Query("DELETE FROM chatepisodeentity WHERE conversation_id = :conversationId")
    suspend fun deleteEpisodeByConversationId(conversationId: String): Int

    @Query("SELECT id FROM chatepisodeentity WHERE conversation_id = :conversationId")
    suspend fun getEpisodeIdsByConversationId(conversationId: String): List<Int>

    @Query("SELECT * FROM chatepisodeentity WHERE conversation_id = :conversationId LIMIT 1")
    suspend fun getEpisodeByConversationId(conversationId: String): ChatEpisodeEntity?

    @Query("SELECT * FROM chatepisodeentity WHERE id = :id")
    suspend fun getEpisodeById(id: Int): ChatEpisodeEntity?
}

data class EmbeddingCacheModelStats(
    val modelId: String,
    val count: Int,
    val estimatedBytes: Long,
)

@Dao
interface EmbeddingCacheDAO {

    @Query("SELECT * FROM embedding_cache WHERE memory_id = :memoryId AND memory_type = :memoryType AND model_id = :modelId LIMIT 1")
    suspend fun getEmbedding(memoryId: Int, memoryType: Int, modelId: String): EmbeddingCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEmbedding(embedding: EmbeddingCacheEntity)

    @Query("SELECT COUNT(*) > 0 FROM embedding_cache WHERE memory_id = :memoryId AND memory_type = :memoryType AND model_id = :modelId")
    suspend fun hasEmbedding(memoryId: Int, memoryType: Int, modelId: String): Boolean

    @Query("DELETE FROM embedding_cache WHERE model_id = :modelId")
    suspend fun deleteByModelId(modelId: String)

    @Query("DELETE FROM embedding_cache WHERE memory_id = :memoryId AND memory_type = :memoryType")
    suspend fun deleteByMemoryId(memoryId: Int, memoryType: Int)

    @Query("SELECT model_id AS modelId, COUNT(*) AS count, COALESCE(SUM(LENGTH(embedding) + COALESCE(LENGTH(embedding_blob), 0)), 0) AS estimatedBytes FROM embedding_cache GROUP BY model_id ORDER BY count DESC")
    suspend fun getModelStats(): List<EmbeddingCacheModelStats>

    @Query("DELETE FROM embedding_cache WHERE model_id NOT IN (:activeModelIds)")
    suspend fun deleteExceptModelIds(activeModelIds: List<String>): Int

    @Query("DELETE FROM embedding_cache")
    suspend fun deleteAllEmbeddings(): Int
}

// ---- ChatAttachmentDao.kt ----
@Dao
interface ChatAttachmentDao {
    @Query("SELECT * FROM chat_attachment")
    fun observeAll(): Flow<List<ChatAttachmentEntity>>

    @Query("SELECT * FROM chat_attachment")
    suspend fun getAll(): List<ChatAttachmentEntity>

    @Query("SELECT * FROM chat_attachment WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ChatAttachmentEntity?

    @Query("SELECT * FROM chat_attachment WHERE file_path = :filePath LIMIT 1")
    suspend fun getByFilePath(filePath: String): ChatAttachmentEntity?

    @Query("SELECT * FROM chat_attachment WHERE sha256 = :sha256 AND deleted = 0 LIMIT 1")
    suspend fun getActiveBySha256(sha256: String): ChatAttachmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ChatAttachmentEntity)

    @Update
    suspend fun update(entity: ChatAttachmentEntity)

    @Query("DELETE FROM chat_attachment WHERE id = :id")
    suspend fun deleteById(id: String)
}

// ---- ConversationAttachmentRefDao.kt ----
@Dao
interface ConversationAttachmentRefDao {
    @Query("SELECT * FROM conversation_attachment_ref")
    fun observeAll(): Flow<List<ConversationAttachmentRefEntity>>

    @Query("SELECT * FROM conversation_attachment_ref")
    suspend fun getAll(): List<ConversationAttachmentRefEntity>

    @Query("SELECT conversation_id FROM conversation_attachment_ref WHERE attachment_id = :attachmentId")
    suspend fun getConversationIdsForAttachment(attachmentId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ConversationAttachmentRefEntity>)

    @Query("DELETE FROM conversation_attachment_ref WHERE conversation_id = :conversationId")
    suspend fun deleteConversationRefs(conversationId: String)

    @Query("DELETE FROM conversation_attachment_ref WHERE attachment_id = :attachmentId")
    suspend fun deleteAttachmentRefs(attachmentId: String)
}

