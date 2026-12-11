package com.todokanai.composepracticenew.data.room

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RemoteStorageInfoDao {

    @Query("SELECT * FROM remote_storage_info")
    fun getAll(): Flow<List<RemoteStorageInfo>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(info: RemoteStorageInfo)

    @Delete
    suspend fun delete(info: RemoteStorageInfo)

    @Query("SELECT * FROM remote_storage_info WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RemoteStorageInfo?
}
