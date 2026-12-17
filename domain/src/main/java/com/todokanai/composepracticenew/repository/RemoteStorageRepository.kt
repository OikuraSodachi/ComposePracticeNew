package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import kotlinx.coroutines.flow.Flow

interface RemoteStorageRepository {
    fun getAll(): Flow<RemoteStorageListing>

    /** 같은 id가 있으면 교체한다. */
    suspend fun insert(item: RemoteStorageItem): RemoteStorageWriteResult

    suspend fun delete(item: RemoteStorageItem): RemoteStorageWriteResult

    suspend fun getById(id: Long): RemoteStorageItem?
}
