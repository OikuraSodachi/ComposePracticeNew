package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import kotlinx.coroutines.flow.Flow

interface RemoteStorageRepository {
    /** 목록을 읽지 못하면 [RemoteStorageListing.Failed]를 내보내고 끝나지 않은 채 다시 읽는다. */
    fun getAll(): Flow<RemoteStorageListing>

    /** [item]을 저장한다. 같은 id가 있으면 교체한다. */
    suspend fun insert(item: RemoteStorageItem): RemoteStorageWriteResult

    suspend fun delete(item: RemoteStorageItem): RemoteStorageWriteResult

    suspend fun getById(id: Long): RemoteStorageItem?
}
