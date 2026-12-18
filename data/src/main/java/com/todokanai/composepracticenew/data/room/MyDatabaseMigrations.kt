package com.todokanai.composepracticenew.data.room

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE remote_storage_info ADD COLUMN protocol TEXT NOT NULL DEFAULT '$PROTOCOL_FTP'")
    }
}
