package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.FileActionRepositoryImpl
import com.todokanai.composepracticenew.repository.FileInfoRepository
import com.todokanai.composepracticenew.repository.FileSearchRepository
import com.todokanai.composepracticenew.repository.LocalFileInfoRepositoryImpl
import com.todokanai.composepracticenew.repository.LocalFileSearchRepositoryImpl
import com.todokanai.composepracticenew.repository.StorageVolumeLoader
import com.todokanai.composepracticenew.repository.StorageVolumeRepository
import com.todokanai.composepracticenew.repository.StorageVolumeRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class LocalFileModule {
    @Binds
    abstract fun bindStorageRepository(impl: StorageVolumeRepositoryImpl): StorageVolumeRepository

    @Binds
    abstract fun bindStorageVolumeLoader(impl: StorageVolumeRepositoryImpl): StorageVolumeLoader

    @Binds
    abstract fun bindFileActionRepository(impl: FileActionRepositoryImpl): FileActionRepository

    @Binds
    abstract fun bindFileInfoRepository(impl: LocalFileInfoRepositoryImpl): FileInfoRepository

    @Binds
    abstract fun bindFileSearchRepository(impl: LocalFileSearchRepositoryImpl): FileSearchRepository
}
