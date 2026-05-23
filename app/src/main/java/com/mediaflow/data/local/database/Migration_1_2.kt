package com.mediaflow.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS radio_stations (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                streamUrl TEXT NOT NULL,
                faviconUrl TEXT,
                tags TEXT NOT NULL,
                country TEXT NOT NULL,
                countryCode TEXT NOT NULL,
                language TEXT,
                codec TEXT NOT NULL,
                bitrate INTEGER NOT NULL,
                addedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}
