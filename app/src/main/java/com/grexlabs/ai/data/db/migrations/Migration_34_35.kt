package com.grexlabs.ai.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds ChatEpisode / EmbeddingCache / UsageStats / ChatAttachment / ConversationAttachmentRef tables.
 */
val Migration_34_35 = object : Migration(34, 35) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ChatEpisodeEntity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `assistant_id` TEXT NOT NULL, `content` TEXT NOT NULL, `embedding` TEXT, `embedding_blob` BLOB, `embedding_model_id` TEXT DEFAULT '', `start_time` INTEGER NOT NULL, `end_time` INTEGER NOT NULL, `last_accessed_at` INTEGER NOT NULL DEFAULT 0, `significance` INTEGER NOT NULL DEFAULT 5, `conversation_id` TEXT DEFAULT '')"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_ChatEpisodeEntity_assistant_id_end_time` ON `ChatEpisodeEntity` (`assistant_id`, `end_time`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_ChatEpisodeEntity_conversation_id` ON `ChatEpisodeEntity` (`conversation_id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `embedding_cache` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `memory_id` INTEGER NOT NULL, `memory_type` INTEGER NOT NULL, `model_id` TEXT NOT NULL, `embedding` TEXT NOT NULL, `embedding_blob` BLOB, `created_at` INTEGER NOT NULL)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_embedding_cache_memory_id_memory_type_model_id` ON `embedding_cache` (`memory_id`, `memory_type`, `model_id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `usage_stats` (`id` INTEGER NOT NULL, `total_conversations` INTEGER NOT NULL, `total_messages` INTEGER NOT NULL, `input_tokens` INTEGER NOT NULL, `output_tokens` INTEGER NOT NULL, `cached_tokens` INTEGER NOT NULL, `app_launches` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `chat_attachment` (`id` TEXT NOT NULL, `file_path` TEXT NOT NULL DEFAULT '', `display_name` TEXT NOT NULL DEFAULT '', `sha256` TEXT NOT NULL, `mime` TEXT NOT NULL DEFAULT '', `kind` TEXT NOT NULL, `size_bytes` INTEGER NOT NULL DEFAULT 0, `width` INTEGER, `height` INTEGER, `ocr_text` TEXT, `ocr_status` TEXT NOT NULL DEFAULT 'NONE', `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `deleted` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_attachment_sha256` ON `chat_attachment` (`sha256`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_chat_attachment_file_path` ON `chat_attachment` (`file_path`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_attachment_kind` ON `chat_attachment` (`kind`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_attachment_deleted` ON `chat_attachment` (`deleted`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `conversation_attachment_ref` (`conversation_id` TEXT NOT NULL, `attachment_id` TEXT NOT NULL, PRIMARY KEY(`conversation_id`, `attachment_id`))"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversation_attachment_ref_attachment_id` ON `conversation_attachment_ref` (`attachment_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversation_attachment_ref_conversation_id` ON `conversation_attachment_ref` (`conversation_id`)")
    }
}
