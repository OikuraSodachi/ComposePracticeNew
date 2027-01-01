package com.todokanai.composepracticenew.di

import android.os.Environment
import com.todokanai.composepracticenew.repository.FileExplorerRepositoryImpl
import com.todokanai.composepracticenew.repository.FileListFlowProducer
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.FtpRootNavigator
import com.todokanai.composepracticenew.repository.NavigableFileSystem
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.PathNavigator
import com.todokanai.composepracticenew.repository.RemoteRootNavigator
import com.todokanai.composepracticenew.repository.StoragePathRules
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted

@Module
@InstallIn(SingletonComponent::class)
abstract class NavigatorModule {
    @Binds
    abstract fun bindLocalPathNavigator(nav: FileNavigatorRepository): PathNavigator

    @Binds @RemoteNavigator
    abstract fun bindRemotePathNavigator(@RemoteNavigator nav: FileNavigatorRepository): PathNavigator

    companion object {
        @Provides @Singleton
        fun provideLocalFileNavigatorRepository(
            listingProducer: FileListFlowProducer,
            @ApplicationScope appScope: CoroutineScope,
            @LocalScreenFileSystems fileSystems: Set<@JvmSuppressWildcards NavigableFileSystem>,
            pathRules: StoragePathRules,
            notices: OperationNoticeReporter
        ): FileNavigatorRepository = FileExplorerRepositoryImpl(
            listingProducer, appScope, SharingStarted.WhileSubscribed(5_000),
            fileSystems = fileSystems,
            pathRules = pathRules,
            notices = notices,
            initialPath = Environment.getExternalStorageDirectory().absolutePath
        )

        @Provides @Singleton @ArchivePickerNavigator
        fun provideArchivePickerNavigatorRepository(
            listingProducer: FileListFlowProducer,
            @ApplicationScope appScope: CoroutineScope,
            @LocalScreenFileSystems fileSystems: Set<@JvmSuppressWildcards NavigableFileSystem>,
            pathRules: StoragePathRules,
            notices: OperationNoticeReporter
        ): FileNavigatorRepository = FileExplorerRepositoryImpl(
            listingProducer, appScope, SharingStarted.WhileSubscribed(5_000),
            fileSystems = fileSystems,
            pathRules = pathRules,
            notices = notices
        )

        @Provides @Singleton @RemoteNavigator
        fun provideRemoteFileNavigatorRepository(
            listingProducer: FileListFlowProducer,
            @ApplicationScope appScope: CoroutineScope,
            @RemoteScreenFileSystems fileSystems: Set<@JvmSuppressWildcards NavigableFileSystem>,
            @RemoteNavigator pathRules: StoragePathRules,
            notices: OperationNoticeReporter
        ): FileNavigatorRepository = FileExplorerRepositoryImpl(listingProducer, appScope, SharingStarted.Lazily, fileSystems, pathRules, notices)

        @Provides @Singleton
        fun provideRemoteRootNavigator(@RemoteNavigator nav: PathNavigator): RemoteRootNavigator = FtpRootNavigator(nav)
    }
}
