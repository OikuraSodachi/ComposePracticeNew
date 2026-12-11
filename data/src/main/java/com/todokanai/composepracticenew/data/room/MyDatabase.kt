package com.todokanai.composepracticenew.data.room

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [User::class, RemoteStorageInfo::class], version = 4, exportSchema = false)
abstract class MyDatabase : RoomDatabase(){

    abstract fun remoteStorageInfoDao() : RemoteStorageInfoDao
}
