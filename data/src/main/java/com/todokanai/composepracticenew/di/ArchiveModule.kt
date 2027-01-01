package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.datasource.ArchiveCompressor
import com.todokanai.composepracticenew.datasource.ArchiveExtractor
import com.todokanai.composepracticenew.datasource.SevenZipArchiveExtractor
import com.todokanai.composepracticenew.datasource.ZipArchiveCompressor
import com.todokanai.composepracticenew.datasource.ZipArchiveExtractor
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.repository.ArchiveAddRepository
import com.todokanai.composepracticenew.repository.ArchiveAddRepositoryImpl
import com.todokanai.composepracticenew.repository.ArchiveContentRepository
import com.todokanai.composepracticenew.repository.ArchiveContentRepositoryImpl
import com.todokanai.composepracticenew.repository.ArchiveEditRepository
import com.todokanai.composepracticenew.repository.ArchiveEditRepositoryImpl
import com.todokanai.composepracticenew.repository.ArchiveEntryCopyRepository
import com.todokanai.composepracticenew.repository.ArchiveEntryCopyRepositoryImpl
import com.todokanai.composepracticenew.repository.ArchiveModifiability
import com.todokanai.composepracticenew.repository.ArchiveModifiabilityImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class ArchiveModule {
    @Binds
    abstract fun bindArchiveContentRepository(impl: ArchiveContentRepositoryImpl): ArchiveContentRepository

    @Binds
    abstract fun bindArchiveEntryCopyRepository(impl: ArchiveEntryCopyRepositoryImpl): ArchiveEntryCopyRepository

    @Binds
    abstract fun bindArchiveAddRepository(impl: ArchiveAddRepositoryImpl): ArchiveAddRepository

    @Binds
    abstract fun bindArchiveEditRepository(impl: ArchiveEditRepositoryImpl): ArchiveEditRepository

    @Binds
    abstract fun bindArchiveModifiability(impl: ArchiveModifiabilityImpl): ArchiveModifiability

    @Binds @IntoSet
    abstract fun bindZipArchiveExtractor(impl: ZipArchiveExtractor): ArchiveExtractor

    @Binds @IntoMap @ArchiveFormatKey(ArchiveFormat.ZIP)
    abstract fun bindZipArchiveCompressor(impl: ZipArchiveCompressor): ArchiveCompressor

    companion object {
        @Provides @IntoSet
        fun provideRarArchiveExtractor(): ArchiveExtractor = SevenZipArchiveExtractor.rar()

        @Provides @IntoSet
        fun provideSevenZipArchiveExtractor(): ArchiveExtractor = SevenZipArchiveExtractor.sevenZip()

        @Provides @IntoSet
        fun provideIsoArchiveExtractor(): ArchiveExtractor = SevenZipArchiveExtractor.iso()
    }
}
