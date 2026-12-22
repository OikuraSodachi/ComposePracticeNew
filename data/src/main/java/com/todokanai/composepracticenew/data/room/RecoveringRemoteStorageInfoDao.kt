package com.todokanai.composepracticenew.data.room

import android.database.sqlite.SQLiteDatabaseCorruptException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecoveringRemoteStorageInfoDao @Inject constructor(
    private val databases: RemoteStorageDatabases,
    private val resets: RemoteStorageResetNotices
) : RemoteStorageInfoDao {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getAll(): Flow<List<RemoteStorageInfo>> =
        databases.current
            .flatMapLatest { rowsOf(it) }
            .retryWhen { cause, attempt ->
                if (cause !is SQLiteDatabaseCorruptException) return@retryWhen false
                databases.replaceIfCorrupt()
                attempt == 0L
            }

    override suspend fun insert(info: RemoteStorageInfo) = recovering { it.insert(info) }

    override suspend fun delete(info: RemoteStorageInfo) = recovering { it.delete(info) }

    override suspend fun getById(id: Long): RemoteStorageInfo? = recovering { it.getById(id) }

    private fun rowsOf(opened: OpenedDatabase): Flow<List<RemoteStorageInfo>> =
        merge(opened.database.remoteStorageInfoDao().getAll(), opened.corruption.asFailure())
            .onEach {
                opened.corruption.throwIfDetected()
                resets.onDatabaseAccessSucceeded()
            }
            .catch { throw opened.failureOf(it) }

    private suspend fun <T> recovering(access: suspend (RemoteStorageInfoDao) -> T): T =
        try {
            attempt(access)
        } catch (_: SQLiteDatabaseCorruptException) {
            databases.replaceIfCorrupt()
            attempt(access)
        }

    private suspend fun <T> attempt(access: suspend (RemoteStorageInfoDao) -> T): T {
        val opened = databases.current.value
        opened.corruption.throwIfDetected()
        val result = try {
            access(opened.database.remoteStorageInfoDao()).also { opened.corruption.throwIfDetected() }
        } catch (e: RuntimeException) {
            throw opened.failureOf(e)
        }
        resets.onDatabaseAccessSucceeded()
        return result
    }
}

private fun DatabaseCorruption.asFailure(): Flow<Nothing> =
    detected.filter { it }.map { throw SQLiteDatabaseCorruptException("database was marked corrupt") }

private fun OpenedDatabase.failureOf(cause: Throwable): Throwable = when {
    cause is CancellationException -> cause
    cause is SQLiteDatabaseCorruptException -> cause.also { corruption.mark() }
    corruption.detected.value -> SQLiteDatabaseCorruptException("database was closed as corrupt").apply { initCause(cause) }
    else -> cause
}
