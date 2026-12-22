package com.todokanai.composepracticenew.repository

import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import com.todokanai.composepracticenew.data.retry.retryOnFailure
import com.todokanai.composepracticenew.data.room.RemoteStorageInfo
import com.todokanai.composepracticenew.data.room.RemoteStorageInfoDao
import com.todokanai.composepracticenew.data.room.StoredProtocol
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageStoreFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteStorageRepositoryImpl @Inject constructor(
    private val dao: RemoteStorageInfoDao
) : RemoteStorageRepository {

    private val writeSuccesses = MutableStateFlow(0L)

    override fun getAll(): Flow<RemoteStorageListing> =
        dao.getAll()
            .map<List<RemoteStorageInfo>, RemoteStorageListing> { list -> RemoteStorageListing.Loaded(list.map { it.toItem() }) }
            .retryOnFailure(writeSuccesses, isRecoverable = { it.storeFailureOrNull() != null }) { cause, _ ->
                emit(RemoteStorageListing.Failed(checkNotNull(cause.storeFailureOrNull()), cause))
            }

    override suspend fun insert(item: RemoteStorageItem): RemoteStorageWriteResult =
        write { dao.insert(item.toEntity()) }

    override suspend fun delete(item: RemoteStorageItem): RemoteStorageWriteResult =
        write { dao.delete(item.toEntity()) }

    override suspend fun getById(id: Long): RemoteStorageItem? =
        dao.getById(id)?.toItem()

    private suspend fun write(change: suspend () -> Unit): RemoteStorageWriteResult =
        try {
            change()
            writeSuccesses.update { it + 1 }
            RemoteStorageWriteResult.Written
        } catch (e: SQLiteException) {
            RemoteStorageWriteResult.Failed(e.storeFailureOrNull() ?: throw e, e)
        }
}

private fun Throwable.storeFailureOrNull(): RemoteStorageStoreFailure? = when (this) {
    is SQLiteFullException -> RemoteStorageStoreFailure.STORAGE_FULL
    is SQLiteDiskIOException, is SQLiteDatabaseCorruptException -> RemoteStorageStoreFailure.DISK_IO
    else -> null
}

private fun RemoteStorageInfo.toItem() = RemoteStorageItem(
    id = id,
    name = name,
    address = address,
    port = port,
    userId = userId,
    password = password,
    settings = settings()
)

private fun RemoteStorageInfo.settings(): RemoteProtocolSettings = when (protocol) {
    StoredProtocol.FTP -> RemoteProtocolSettings.Ftp(encoding)
}

private fun RemoteStorageItem.toEntity() = when (val settings = settings) {
    is RemoteProtocolSettings.Ftp -> RemoteStorageInfo(
        id = id,
        name = name,
        address = address,
        port = port,
        userId = userId,
        password = password,
        protocol = StoredProtocol.FTP,
        encoding = settings.encoding
    )
}
