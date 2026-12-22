package com.todokanai.composepracticenew.data.room

import android.content.Context
import android.database.sqlite.SQLiteDiskIOException
import com.todokanai.composepracticenew.datasource.replaceFileAtomically
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

class CorruptDatabaseRecord @Inject constructor(@ApplicationContext private val context: Context) {

    private val record: File get() = File(context.noBackupFilesDir, "room_db_corrupt")

    fun moveHere(database: File) {
        if (!database.exists()) return
        try {
            replaceFileAtomically(database, record)
        } catch (e: IOException) {
            throw SQLiteDiskIOException("corrupt database could not be moved away").apply { initCause(e) }
        }
    }

    fun exists(): Boolean = record.exists()

    fun erase() {
        record.delete()
    }
}
