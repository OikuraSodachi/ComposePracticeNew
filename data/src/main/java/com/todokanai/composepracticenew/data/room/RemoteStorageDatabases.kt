package com.todokanai.composepracticenew.data.room

import android.content.Context
import androidx.room.Room
import com.todokanai.composepracticenew.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

class OpenedDatabase(val database: MyDatabase, val corruption: DatabaseCorruption, private val work: DatabaseWork) {

    suspend fun closeAfterWork() = work.runWhenIdle { database.close() }
}

@Singleton
class RemoteStorageDatabases @Inject constructor(
    @ApplicationContext private val context: Context,
    private val resets: RemoteStorageResetNotices,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    private val replacing = Mutex()

    private val _current = MutableStateFlow(open())
    val current: StateFlow<OpenedDatabase> = _current.asStateFlow()

    suspend fun replaceIfCorrupt() = replacing.withLock {
        val opened = _current.value
        if (opened.corruption.detected.value) withContext(ioDispatcher) { replace(opened) }
    }

    private suspend fun replace(corrupt: OpenedDatabase) {
        corrupt.closeAfterWork()
        resets.moveAway(context.getDatabasePath(DATABASE_NAME))
        context.deleteDatabase(DATABASE_NAME)
        _current.value = open()
    }

    private fun open(): OpenedDatabase {
        val corruption = DatabaseCorruption()
        val work = DatabaseWork(ioDispatcher.asExecutor())
        val database = Room.databaseBuilder(context, MyDatabase::class.java, DATABASE_NAME)
            .openHelperFactory(GuardedOpenHelperFactory(corruption))
            .setQueryExecutor(work)
            .setTransactionExecutor(work)
            .addMigrations(MIGRATION_3_4)
            .fallbackToDestructiveMigrationFrom(VERSION_WITHOUT_REMOTE_STORAGE)
            .build()
        return OpenedDatabase(database, corruption, work)
    }

    private companion object {
        const val DATABASE_NAME = "room_db"
        const val VERSION_WITHOUT_REMOTE_STORAGE = 1
    }
}
