package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.data.datastore.DataStoreRepository
import com.todokanai.composepracticenew.data.datastore.NotificationSettingsStore
import com.todokanai.composepracticenew.data.datastore.PreferenceFailureNotices
import com.todokanai.composepracticenew.data.datastore.TransferLimitStore
import com.todokanai.composepracticenew.repository.NotificationSettingsRepository
import com.todokanai.composepracticenew.repository.PreferenceFailureRepository
import com.todokanai.composepracticenew.repository.SortPreferenceRepository
import com.todokanai.composepracticenew.repository.TransferLimitReader
import com.todokanai.composepracticenew.repository.TransferLimitRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class PreferenceModule {
    @Binds
    abstract fun bindSortPreferenceRepository(impl: DataStoreRepository): SortPreferenceRepository

    @Binds
    abstract fun bindNotificationSettingsRepository(impl: NotificationSettingsStore): NotificationSettingsRepository

    @Binds
    abstract fun bindTransferLimitRepository(impl: TransferLimitStore): TransferLimitRepository

    @Binds
    abstract fun bindTransferLimitReader(impl: TransferLimitStore): TransferLimitReader

    @Binds
    abstract fun bindPreferenceFailureRepository(impl: PreferenceFailureNotices): PreferenceFailureRepository
}
