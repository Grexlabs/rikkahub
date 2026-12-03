package com.grexlabs.ai.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    indices = [
        Index(value = ["assistant_id", "end_time"]),
        Index(value = ["conversation_id"])
    ]
)
data class ChatEpisodeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    @ColumnInfo("assistant_id")
    val assistantId: String,
    @ColumnInfo("content")
    val content: String,
    @ColumnInfo("embedding")
    val embedding: String? = null,
    @ColumnInfo(name = "embedding_blob", typeAffinity = ColumnInfo.BLOB)
    val embeddingBlob: ByteArray? = null,
    @ColumnInfo(name = "embedding_model_id", defaultValue = "")
    val embeddingModelId: String? = null,
    @ColumnInfo("start_time")
    val startTime: Long,
    @ColumnInfo("end_time")
    val endTime: Long,
    @ColumnInfo(name = "last_accessed_at", defaultValue = "0")
    val lastAccessedAt: Long,
    @ColumnInfo(name = "significance", defaultValue = "5")
    val significance: Int = 5,
    @ColumnInfo(name = "conversation_id", defaultValue = "")
    val conversationId: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChatEpisodeEntity) return false
        if (id != other.id) return false
        if (assistantId != other.assistantId) return false
        if (content != other.content) return false
        if (embedding != other.embedding) return false
        if (!embeddingBlob.contentEquals(other.embeddingBlob)) return false
        if (embeddingModelId != other.embeddingModelId) return false
        if (startTime != other.startTime) return false
        if (endTime != other.endTime) return false
        if (lastAccessedAt != other.lastAccessedAt) return false
        if (significance != other.significance) return false
        if (conversationId != other.conversationId) return false
        return true
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + assistantId.hashCode()
        result = 31 * result + content.hashCode()
        result = 31 * result + (embedding?.hashCode() ?: 0)
        result = 31 * result + (embeddingBlob?.contentHashCode() ?: 0)
        result = 31 * result + (embeddingModelId?.hashCode() ?: 0)
        result = 31 * result + startTime.hashCode()
        result = 31 * result + endTime.hashCode()
        result = 31 * result + lastAccessedAt.hashCode()
        result = 31 * result + significance
        result = 31 * result + (conversationId?.hashCode() ?: 0)
        return result
    }
}

/**
 * Single-row accumulator table for persistent usage statistics.
 * Values only increase (never decrease), so stats survive chat deletion.
 */
@Entity(tableName = "usage_stats")
data class UsageStatsEntity(
    @PrimaryKey
    val id: Int = 1,
    @ColumnInfo(name = "total_conversations")
    val totalConversations: Long = 0L,
    @ColumnInfo(name = "total_messages")
    val totalMessages: Long = 0L,
    @ColumnInfo(name = "input_tokens")
    val inputTokens: Long = 0L,
    @ColumnInfo(name = "output_tokens")
    val outputTokens: Long = 0L,
    @ColumnInfo(name = "cached_tokens")
    val cachedTokens: Long = 0L,
    @ColumnInfo(name = "app_launches")
    val appLaunches: Long = 0L,
)

/**
 * Cache for memory embeddings, keyed by (memoryId, memoryType, modelId).
 * This allows embeddings to persist across model switches.
 * When switching back to a previously-used model, the cached embedding is reused.
 */
@Entity(
    tableName = "embedding_cache",
    indices = [Index(value = ["memory_id", "memory_type", "model_id"], unique = true)]
)
data class EmbeddingCacheEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "memory_id") val memoryId: Int,
    @ColumnInfo(name = "memory_type") val memoryType: Int,
    @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "embedding") val embedding: String,
    @ColumnInfo(name = "embedding_blob", typeAffinity = ColumnInfo.BLOB) val embeddingBlob: ByteArray? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EmbeddingCacheEntity) return false
        if (id != other.id) return false
        if (memoryId != other.memoryId) return false
        if (memoryType != other.memoryType) return false
        if (modelId != other.modelId) return false
        if (embedding != other.embedding) return false
        if (!embeddingBlob.contentEquals(other.embeddingBlob)) return false
        if (createdAt != other.createdAt) return false
        return true
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + memoryId
        result = 31 * result + memoryType
        result = 31 * result + modelId.hashCode()
        result = 31 * result + embedding.hashCode()
        result = 31 * result + (embeddingBlob?.contentHashCode() ?: 0)
        result = 31 * result + createdAt.hashCode()
        return result
    }
}

// ---- ChatAttachmentEntity.kt ----
@Entity(
    tableName = "chat_attachment",
    indices = [
        Index(value = ["sha256"]),
        Index(value = ["file_path"], unique = true),
        Index(value = ["kind"]),
        Index(value = ["deleted"]),
    ]
)
data class ChatAttachmentEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "file_path", defaultValue = "")
    val filePath: String,
    @ColumnInfo(name = "display_name", defaultValue = "")
    val displayName: String,
    @ColumnInfo(name = "sha256")
    val sha256: String,
    @ColumnInfo(name = "mime", defaultValue = "")
    val mime: String,
    @ColumnInfo(name = "kind")
    val kind: String,
    @ColumnInfo(name = "size_bytes", defaultValue = "0")
    val sizeBytes: Long,
    @ColumnInfo(name = "width")
    val width: Int? = null,
    @ColumnInfo(name = "height")
    val height: Int? = null,
    @ColumnInfo(name = "ocr_text")
    val ocrText: String? = null,
    @ColumnInfo(name = "ocr_status", defaultValue = "NONE")
    val ocrStatus: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "deleted", defaultValue = "0")
    val deleted: Boolean = false,
)

// ---- ConversationAttachmentRefEntity.kt ----
@Entity(
    tableName = "conversation_attachment_ref",
    primaryKeys = ["conversation_id", "attachment_id"],
    indices = [
        Index(value = ["attachment_id"]),
        Index(value = ["conversation_id"]),
    ]
)
data class ConversationAttachmentRefEntity(
    @ColumnInfo(name = "conversation_id")
    val conversationId: String,
    @ColumnInfo(name = "attachment_id")
    val attachmentId: String,
)

// ---- MemoryType extract ----
object MemoryType {
    const val CORE = 0
    const val EPISODIC = 1
}

