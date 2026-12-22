package com.todokanai.composepracticenew.data.room

import android.content.Context
import androidx.room.Room
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

class OpenedDatabase(val database: MyDatabase, val corruption: DatabaseCorruption)

@Singleton
class RemoteStorageDatabases @Inject constructor(
    @ApplicationContext private val context: Context,
    private val resets: RemoteStorageResetNotices
) {
    private val replacing = Mutex()

    private val _current = MutableStateFlow(open())
    val current: StateFlow<OpenedDatabase> = _current.asStateFlow()

    suspend fun replaceIfCorrupt() = replacing.withLock {
        val opened = _current.value
        if (opened.corruption.detected.value) withContext(Dispatchers.IO) { replace(opened) }
    }

    private fun replace(corrupt: OpenedDatabase) {
        corrupt.database.close()
        context.deleteDatabase(DATABASE_NAME)
        resets.onDatabaseDeleted()
        _current.value = open()
    }

    private fun open(): OpenedDatabase {
        val corruption = DatabaseCorruption()
        val database = Room.databaseBuilder(context, MyDatabase::class.java, DATABASE_NAME)
            .openHelperFactory(GuardedOpenHelperFactory(corruption))
            .addMigrations(MIGRATION_3_4)
            .fallbackToDestructiveMigrationFrom(VERSION_WITHOUT_REMOTE_STORAGE)
            .build()
        return OpenedDatabase(database, corruption)
    }

    private companion object {
        const val DATABASE_NAME = "room_db"
        const val VERSION_WITHOUT_REMOTE_STORAGE = 1
    }
}
