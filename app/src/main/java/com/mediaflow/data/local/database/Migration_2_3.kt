package com.mediaflow.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE media_items ADD COLUMN media_type TEXT NOT NULL DEFAULT 'AUDIO'"
        )
        db.execSQL(
            "ALTER TABLE cache_entries ADD COLUMN cache_type TEXT NOT NULL DEFAULT 'AUDIO'"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_media_items_media_type ON media_items(media_type)"
        )
    }
}
