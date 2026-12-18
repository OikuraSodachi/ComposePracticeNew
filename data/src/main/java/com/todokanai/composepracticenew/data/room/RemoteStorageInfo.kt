package com.todokanai.composepracticenew.data.room

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class StoredProtocol { FTP }

internal const val PROTOCOL_FTP = "FTP"

@Entity(tableName = "remote_storage_info")
data class RemoteStorageInfo(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo val id: Long = 0,
    @ColumnInfo val name: String,
    @ColumnInfo val address: String,
    @ColumnInfo val port: Int,
    @ColumnInfo val userId: String,
    @ColumnInfo val password: String,
    @ColumnInfo(defaultValue = PROTOCOL_FTP) val protocol: StoredProtocol,
    @ColumnInfo val encoding: String
)
