package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteServer
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import kotlinx.coroutines.flow.Flow

interface RemoteStorageRepository {
    fun getAll(): Flow<RemoteStorageListing>

    /** 새 id를 붙여 저장한다. */
    suspend fun add(server: RemoteServer): RemoteStorageWriteResult

    /** [id]로 저장된 서버를 교체한다. 그 서버가 이미 지워졌으면 같은 id로 다시 저장한다. */
    suspend fun replace(id: Long, server: RemoteServer): RemoteStorageWriteResult

    suspend fun delete(item: RemoteStorageItem): RemoteStorageWriteResult
}
