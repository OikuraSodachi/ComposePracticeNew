package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.repository.FileSystemNameMatching
import com.todokanai.composepracticenew.repository.FileSystemNameRules
import com.todokanai.composepracticenew.repository.FileSystemPathRules
import com.todokanai.composepracticenew.repository.FtpFileSystem
import com.todokanai.composepracticenew.repository.LocalFileSystem
import com.todokanai.composepracticenew.repository.NameMatchFileSystem
import com.todokanai.composepracticenew.repository.NameRuleFileSystem
import com.todokanai.composepracticenew.repository.NavigableFileSystem
import com.todokanai.composepracticenew.repository.PathRuleFileSystem
import com.todokanai.composepracticenew.repository.StorageNameMatching
import com.todokanai.composepracticenew.repository.StorageNameRules
import com.todokanai.composepracticenew.repository.StoragePathRules
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FileSystemModule {
    @Binds @IntoSet
    abstract fun bindFtpNavigableFileSystem(impl: FtpFileSystem): NavigableFileSystem

    @Binds @IntoSet
    abstract fun bindLocalNavigableFileSystem(impl: LocalFileSystem): NavigableFileSystem

    @Binds @IntoSet
    abstract fun bindFtpPathRuleFileSystem(impl: FtpFileSystem): PathRuleFileSystem

    @Binds @IntoSet
    abstract fun bindLocalPathRuleFileSystem(impl: LocalFileSystem): PathRuleFileSystem

    @Binds @IntoSet
    abstract fun bindFtpNameRuleFileSystem(impl: FtpFileSystem): NameRuleFileSystem

    @Binds @IntoSet
    abstract fun bindLocalNameRuleFileSystem(impl: LocalFileSystem): NameRuleFileSystem

    @Binds @IntoSet
    abstract fun bindFtpNameMatchFileSystem(impl: FtpFileSystem): NameMatchFileSystem

    @Binds @IntoSet
    abstract fun bindLocalNameMatchFileSystem(impl: LocalFileSystem): NameMatchFileSystem

    companion object {
        @Provides @LocalScreenFileSystems
        fun provideLocalScreenNavigableFileSystems(localFileSystem: LocalFileSystem): Set<NavigableFileSystem> =
            setOf(localFileSystem)

        @Provides @LocalScreenFileSystems
        fun provideLocalScreenPathRuleFileSystems(localFileSystem: LocalFileSystem): Set<PathRuleFileSystem> =
            setOf(localFileSystem)

        @Provides @LocalScreenFileSystems
        fun provideLocalScreenNameRuleFileSystems(localFileSystem: LocalFileSystem): Set<NameRuleFileSystem> =
            setOf(localFileSystem)

        @Provides @RemoteScreenFileSystems
        fun provideRemoteScreenNavigableFileSystems(fileSystems: Set<@JvmSuppressWildcards NavigableFileSystem>): Set<NavigableFileSystem> =
            fileSystems

        @Provides @RemoteScreenFileSystems
        fun provideRemoteScreenPathRuleFileSystems(fileSystems: Set<@JvmSuppressWildcards PathRuleFileSystem>): Set<PathRuleFileSystem> =
            fileSystems

        @Provides @RemoteScreenFileSystems
        fun provideRemoteScreenNameRuleFileSystems(fileSystems: Set<@JvmSuppressWildcards NameRuleFileSystem>): Set<NameRuleFileSystem> =
            fileSystems

        @Provides @Singleton
        fun provideLocalStoragePathRules(@LocalScreenFileSystems fileSystems: Set<@JvmSuppressWildcards PathRuleFileSystem>): StoragePathRules =
            FileSystemPathRules(fileSystems)

        @Provides @Singleton @RemoteNavigator
        fun provideRemoteStoragePathRules(@RemoteScreenFileSystems fileSystems: Set<@JvmSuppressWildcards PathRuleFileSystem>): StoragePathRules =
            FileSystemPathRules(fileSystems)

        @Provides @Singleton
        fun provideLocalStorageNameRules(@LocalScreenFileSystems fileSystems: Set<@JvmSuppressWildcards NameRuleFileSystem>): StorageNameRules =
            FileSystemNameRules(fileSystems)

        @Provides @Singleton @RemoteNavigator
        fun provideRemoteStorageNameRules(@RemoteScreenFileSystems fileSystems: Set<@JvmSuppressWildcards NameRuleFileSystem>): StorageNameRules =
            FileSystemNameRules(fileSystems)

        @Provides @Singleton
        fun provideStorageNameMatching(fileSystems: Set<@JvmSuppressWildcards NameMatchFileSystem>): StorageNameMatching =
            FileSystemNameMatching(fileSystems)
    }
}
