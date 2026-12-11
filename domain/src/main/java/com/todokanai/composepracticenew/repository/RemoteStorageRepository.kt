package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteStorageItem
import kotlinx.coroutines.flow.Flow

interface RemoteStorageRepository {
    fun getAll(): Flow<List<RemoteStorageItem>>

    /** [item]을 저장한다. 같은 id가 있으면 교체한다. */
    suspend fun insert(item: RemoteStorageItem)

    suspend fun delete(item: RemoteStorageItem)

    suspend fun getById(id: Long): RemoteStorageItem?
}
