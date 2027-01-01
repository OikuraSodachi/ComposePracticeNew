package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.data.room.RemoteStorageResetNotices
import com.todokanai.composepracticenew.repository.FolderEntryNamesRepository
import com.todokanai.composepracticenew.repository.FtpRepositoryImpl
import com.todokanai.composepracticenew.repository.RemoteConnectionController
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import com.todokanai.composepracticenew.repository.RemoteFileMutationRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.RemoteSessionProvider
import com.todokanai.composepracticenew.repository.RemoteStorageRepository
import com.todokanai.composepracticenew.repository.RemoteStorageRepositoryImpl
import com.todokanai.composepracticenew.repository.RemoteStorageResetRepository
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureReporter
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureRepository
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailures
import com.todokanai.composepracticenew.repository.UploadEntryNamesRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RemoteModule {
    @Binds
    abstract fun bindRemoteStorageRepository(impl: RemoteStorageRepositoryImpl): RemoteStorageRepository

    @Binds
    abstract fun bindRemoteStorageResetRepository(impl: RemoteStorageResetNotices): RemoteStorageResetRepository

    @Binds
    abstract fun bindRemoteStorageWriteFailureRepository(impl: RemoteStorageWriteFailures): RemoteStorageWriteFailureRepository

    @Binds
    abstract fun bindRemoteStorageWriteFailureReporter(impl: RemoteStorageWriteFailures): RemoteStorageWriteFailureReporter

    @Binds
    abstract fun bindRemoteConnectionRepository(impl: FtpRepositoryImpl): RemoteConnectionRepository

    @Binds
    abstract fun bindRemoteConnectionController(impl: FtpRepositoryImpl): RemoteConnectionController

    @Binds
    abstract fun bindRemoteSessionProvider(impl: FtpRepositoryImpl): RemoteSessionProvider

    @Binds
    abstract fun bindRemoteFileTransferRepository(impl: FtpRepositoryImpl): RemoteFileTransferRepository

    @Binds
    abstract fun bindRemoteFileMutationRepository(impl: FtpRepositoryImpl): RemoteFileMutationRepository

    @Binds
    abstract fun bindFolderEntryNamesRepository(impl: UploadEntryNamesRepositoryImpl): FolderEntryNamesRepository
}
