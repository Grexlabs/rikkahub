package com.grexlabs.ai.data.db.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds lastchat conversation fields: truncate_index, is_consolidated, enabled_mode_ids,
 * enabled_lorebook_ids, context_summary, context_summary_up_to_index, last_prune_*,
 * last_refresh_time, is_fork, last_model_id.
 */
val Migration_35_36 = object : Migration(35, 36) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN truncate_index INTEGER NOT NULL DEFAULT -1")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN is_consolidated INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN enabled_mode_ids TEXT NOT NULL DEFAULT '[]'")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN enabled_lorebook_ids TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN context_summary TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN context_summary_up_to_index INTEGER NOT NULL DEFAULT -1")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN last_prune_time INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN last_prune_message_count INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN last_refresh_time INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN is_fork INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE ConversationEntity ADD COLUMN last_model_id TEXT NOT NULL DEFAULT ''")
    }
}
