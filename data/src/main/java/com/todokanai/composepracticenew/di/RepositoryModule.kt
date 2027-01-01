package com.todokanai.composepracticenew.di

import android.os.Environment
import com.todokanai.composepracticenew.data.datastore.DataStoreRepository
import com.todokanai.composepracticenew.data.datastore.NotificationSettingsStore
import com.todokanai.composepracticenew.data.datastore.PreferenceFailureNotices
import com.todokanai.composepracticenew.data.datastore.TransferLimitStore
import com.todokanai.composepracticenew.data.notice.ConnectionLossNoticeReporter
import com.todokanai.composepracticenew.data.room.RemoteStorageResetNotices
import com.todokanai.composepracticenew.datasource.ArchiveCompressor
import com.todokanai.composepracticenew.datasource.ArchiveExtractor
import com.todokanai.composepracticenew.datasource.SevenZipArchiveExtractor
import com.todokanai.composepracticenew.datasource.ZipArchiveCompressor
import com.todokanai.composepracticenew.datasource.ZipArchiveExtractor
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.FileActionRepositoryImpl
import com.todokanai.composepracticenew.repository.ArchiveContentRepository
import com.todokanai.composepracticenew.repository.ArchiveContentRepositoryImpl
import com.todokanai.composepracticenew.repository.ArchiveAddRepository
import com.todokanai.composepracticenew.repository.ArchiveAddRepositoryImpl
import com.todokanai.composepracticenew.repository.ArchiveEditRepository
import com.todokanai.composepracticenew.repository.ArchiveEditRepositoryImpl
import com.todokanai.composepracticenew.repository.ArchiveEntryCopyRepository
import com.todokanai.composepracticenew.repository.ArchiveEntryCopyRepositoryImpl
import com.todokanai.composepracticenew.repository.ArchiveModifiability
import com.todokanai.composepracticenew.repository.ArchiveModifiabilityImpl
import com.todokanai.composepracticenew.repository.FileExplorerRepositoryImpl
import com.todokanai.composepracticenew.repository.FileListFlowProducer
import com.todokanai.composepracticenew.repository.FileSystemNameMatching
import com.todokanai.composepracticenew.repository.FileSystemNameRules
import com.todokanai.composepracticenew.repository.FileSystemPathRules
import com.todokanai.composepracticenew.repository.FileInfoRepository
import com.todokanai.composepracticenew.repository.FolderEntryNamesRepository
import com.todokanai.composepracticenew.repository.LocalFileInfoRepositoryImpl
import com.todokanai.composepracticenew.repository.UploadEntryNamesRepositoryImpl
import com.todokanai.composepracticenew.repository.FileSearchRepository
import com.todokanai.composepracticenew.repository.LocalFileSearchRepositoryImpl
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.FtpFileSystem
import com.todokanai.composepracticenew.repository.FtpRepositoryImpl
import com.todokanai.composepracticenew.repository.FtpRootNavigator
import com.todokanai.composepracticenew.repository.LocalFileSystem
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.OperationNoticeRepository
import com.todokanai.composepracticenew.repository.OperationQuestionAsker
import com.todokanai.composepracticenew.repository.OperationQuestionRepository
import com.todokanai.composepracticenew.repository.OperationQuestions
import com.todokanai.composepracticenew.repository.ConnectAttemptListener
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.repository.ConnectFailureAlertRepository
import com.todokanai.composepracticenew.repository.ConnectFailureAlerts
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository
import com.todokanai.composepracticenew.repository.ConnectionLossNotices
import com.todokanai.composepracticenew.repository.OperationNotices
import com.todokanai.composepracticenew.repository.NameMatchFileSystem
import com.todokanai.composepracticenew.repository.NameRuleFileSystem
import com.todokanai.composepracticenew.repository.NavigableFileSystem
import com.todokanai.composepracticenew.repository.PathNavigator
import com.todokanai.composepracticenew.repository.PathRuleFileSystem
import com.todokanai.composepracticenew.repository.PreferenceFailureRepository
import com.todokanai.composepracticenew.repository.ProgressReporter
import com.todokanai.composepracticenew.repository.ProgressRepository
import com.todokanai.composepracticenew.repository.ProgressTracker
import com.todokanai.composepracticenew.repository.RemoteConnectionController
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import com.todokanai.composepracticenew.repository.RemoteFileMutationRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.RemoteRootNavigator
import com.todokanai.composepracticenew.repository.RemoteSessionProvider
import com.todokanai.composepracticenew.repository.RemoteStorageRepository
import com.todokanai.composepracticenew.repository.RemoteStorageRepositoryImpl
import com.todokanai.composepracticenew.repository.RemoteStorageResetRepository
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureReporter
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureRepository
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailures
import com.todokanai.composepracticenew.repository.NotificationSettingsRepository
import com.todokanai.composepracticenew.repository.SortPreferenceRepository
import com.todokanai.composepracticenew.repository.TransferLimitReader
import com.todokanai.composepracticenew.repository.TransferLimitRepository
import com.todokanai.composepracticenew.repository.StorageNameMatching
import com.todokanai.composepracticenew.repository.StorageNameRules
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.repository.StorageVolumeLoader
import com.todokanai.composepracticenew.repository.StorageVolumeRepository
import com.todokanai.composepracticenew.repository.StorageVolumeRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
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

    @Binds
    abstract fun bindRemoteStorageRepository(impl: RemoteStorageRepositoryImpl): RemoteStorageRepository

    @Binds
    abstract fun bindRemoteStorageResetRepository(impl: RemoteStorageResetNotices): RemoteStorageResetRepository

    @Binds
    abstract fun bindStorageRepository(impl: StorageVolumeRepositoryImpl): StorageVolumeRepository

    @Binds
    abstract fun bindStorageVolumeLoader(impl: StorageVolumeRepositoryImpl): StorageVolumeLoader

    @Binds
    abstract fun bindLocalPathNavigator(nav: FileNavigatorRepository): PathNavigator

    @Binds @RemoteNavigator
    abstract fun bindRemotePathNavigator(@RemoteNavigator nav: FileNavigatorRepository): PathNavigator

    @Binds
    abstract fun bindFileActionRepository(impl: FileActionRepositoryImpl): FileActionRepository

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

    @Binds
    abstract fun bindFileInfoRepository(impl: LocalFileInfoRepositoryImpl): FileInfoRepository

    @Binds
    abstract fun bindFolderEntryNamesRepository(impl: UploadEntryNamesRepositoryImpl): FolderEntryNamesRepository

    @Binds
    abstract fun bindFileSearchRepository(impl: LocalFileSearchRepositoryImpl): FileSearchRepository

    @Binds
    abstract fun bindProgressRepository(impl: ProgressTracker): ProgressRepository

    @Binds
    abstract fun bindProgressReporter(impl: ProgressTracker): ProgressReporter

    @Binds
    abstract fun bindOperationNoticeRepository(impl: OperationNotices): OperationNoticeRepository

    @Binds
    abstract fun bindOperationNoticeReporter(impl: OperationNotices): OperationNoticeReporter

    @Binds
    abstract fun bindConnectionLossNoticeRepository(impl: ConnectionLossNotices): ConnectionLossNoticeRepository

    @Binds
    abstract fun bindConnectionLossNoticeReporter(impl: ConnectionLossNotices): ConnectionLossNoticeReporter

    @Binds
    abstract fun bindConnectFailureAlertRepository(impl: ConnectFailureAlerts): ConnectFailureAlertRepository

    @Binds
    abstract fun bindConnectFailureAlertReporter(impl: ConnectFailureAlerts): ConnectFailureAlertReporter

    @Binds
    abstract fun bindConnectAttemptListener(impl: ConnectFailureAlerts): ConnectAttemptListener

    @Binds
    abstract fun bindRemoteStorageWriteFailureRepository(impl: RemoteStorageWriteFailures): RemoteStorageWriteFailureRepository

    @Binds
    abstract fun bindRemoteStorageWriteFailureReporter(impl: RemoteStorageWriteFailures): RemoteStorageWriteFailureReporter

    @Binds
    abstract fun bindOperationQuestionAsker(impl: OperationQuestions): OperationQuestionAsker

    @Binds
    abstract fun bindOperationQuestionRepository(impl: OperationQuestions): OperationQuestionRepository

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
