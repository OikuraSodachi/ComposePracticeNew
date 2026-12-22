package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.data.room.RecoveringRemoteStorageInfoDao
import com.todokanai.composepracticenew.data.room.RemoteStorageInfoDao
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@InstallIn(SingletonComponent::class)
@Module
abstract class DatabaseModule {

    @Binds
    abstract fun bindRemoteStorageInfoDao(impl: RecoveringRemoteStorageInfoDao): RemoteStorageInfoDao
}
