package com.todokanai.composepracticenew.di

import android.os.Environment
import com.todokanai.composepracticenew.data.datastore.DataStoreRepository
import com.todokanai.composepracticenew.data.datastore.PreferenceFailureNotices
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
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.repository.ConnectFailureAlertRepository
import com.todokanai.composepracticenew.repository.ConnectFailureAlerts
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeReporter
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository
import com.todokanai.composepracticenew.repository.ConnectionLossNotices
import com.todokanai.composepracticenew.repository.OperationNotices
import com.todokanai.composepracticenew.repository.NameMatchFileSystem
import com.todokanai.composepracticenew.repository.NameRuleFileSystem
import com.todokanai.composepracticenew.repository.NavigableFileSystem
import com.todokanai.composepracticenew.repository.PathRuleFileSystem
import com.todokanai.composepracticenew.repository.PreferenceFailureRepository
import com.todokanai.composepracticenew.repository.ProgressReporter
import com.todokanai.composepracticenew.repository.ProgressRepository
import com.todokanai.composepracticenew.repository.ProgressTracker
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import com.todokanai.composepracticenew.repository.RemoteFileMutationRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.RemoteRootNavigator
import com.todokanai.composepracticenew.repository.RemoteSessionProvider
import com.todokanai.composepracticenew.repository.RemoteStorageRepository
import com.todokanai.composepracticenew.repository.RemoteStorageRepositoryImpl
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureReporter
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureRepository
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailures
import com.todokanai.composepracticenew.repository.SortPreferenceRepository
import com.todokanai.composepracticenew.repository.StorageNameMatching
import com.todokanai.composepracticenew.repository.StorageNameRules
import com.todokanai.composepracticenew.repository.StoragePathRules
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
    abstract fun bindPreferenceFailureRepository(impl: PreferenceFailureNotices): PreferenceFailureRepository

    @Binds
    abstract fun bindRemoteStorageRepository(impl: RemoteStorageRepositoryImpl): RemoteStorageRepository

    @Binds
    abstract fun bindStorageRepository(impl: StorageVolumeRepositoryImpl): StorageVolumeRepository

    @Binds
    abstract fun bindFileActionRepository(impl: FileActionRepositoryImpl): FileActionRepository

    /** 내용 보기는 로컬 목록 화면에서만 열리므로 로컬 구현만 바인딩한다. */
    @Binds
    abstract fun bindArchiveContentRepository(impl: ArchiveContentRepositoryImpl): ArchiveContentRepository

    /** 고른 항목 복사는 내용 보기(로컬 압축 파일)에서만 시작하므로 로컬 구현만 바인딩한다. */
    @Binds
    abstract fun bindArchiveEntryCopyRepository(impl: ArchiveEntryCopyRepositoryImpl): ArchiveEntryCopyRepository

    /** 압축 파일에 추가는 로컬 목록에서 고른 항목을 로컬 압축 파일에 넣으므로 로컬 구현만 바인딩한다. */
    @Binds
    abstract fun bindArchiveAddRepository(impl: ArchiveAddRepositoryImpl): ArchiveAddRepository

    /** 압축 파일 안의 항목 고치기는 내용 보기(로컬 압축 파일)에서만 시작하므로 로컬 구현만 바인딩한다. */
    @Binds
    abstract fun bindArchiveEditRepository(impl: ArchiveEditRepositoryImpl): ArchiveEditRepository

    /** 압축 파일을 바꾸는 작업(추가·고치기)은 로컬 압축 파일에서만 하므로 로컬 구현만 바인딩한다. */
    @Binds
    abstract fun bindArchiveModifiability(impl: ArchiveModifiabilityImpl): ArchiveModifiability

    /** 정보 다이얼로그는 로컬 목록 화면에만 있으므로 로컬 구현만 바인딩한다. 원격 화면에 붙이려면 원격 구현을 따로 둔다. */
    @Binds
    abstract fun bindFileInfoRepository(impl: LocalFileInfoRepositoryImpl): FileInfoRepository

    /** 업로드 원본은 로컬 항목뿐이므로 로컬 구현만 바인딩한다. */
    @Binds
    abstract fun bindFolderEntryNamesRepository(impl: UploadEntryNamesRepositoryImpl): FolderEntryNamesRepository

    /** 파일 검색은 로컬 목록 화면에만 있으므로 로컬 구현만 바인딩한다. 원격(FTP)은 폴더마다 LIST를 보내 하나뿐인 연결을 나눠 써야 해 범위 밖이다. */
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
    abstract fun bindRemoteStorageWriteFailureRepository(impl: RemoteStorageWriteFailures): RemoteStorageWriteFailureRepository

    @Binds
    abstract fun bindRemoteStorageWriteFailureReporter(impl: RemoteStorageWriteFailures): RemoteStorageWriteFailureReporter

    @Binds
    abstract fun bindOperationQuestionAsker(impl: OperationQuestions): OperationQuestionAsker

    @Binds
    abstract fun bindOperationQuestionRepository(impl: OperationQuestions): OperationQuestionRepository

    /** 여러 프로토콜의 동시 지원은 범위 밖이며, 두 번째 프로토콜을 구현할 때 저장 항목의 프로토콜로 구현을 고르는 라우터를 함께 추가한다. */
    @Binds
    abstract fun bindRemoteConnectionRepository(impl: FtpRepositoryImpl): RemoteConnectionRepository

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

        /** 로컬 화면이 탐색하는 파일 시스템 집합. 로컬 화면은 로컬 경로만 다룬다. */
        @Provides @LocalScreenFileSystems
        fun provideLocalScreenNavigableFileSystems(localFileSystem: LocalFileSystem): Set<NavigableFileSystem> =
            setOf(localFileSystem)

        /** 로컬 화면의 경로 규칙을 정하는 파일 시스템 집합. 로컬 화면은 로컬 경로만 다룬다. */
        @Provides @LocalScreenFileSystems
        fun provideLocalScreenPathRuleFileSystems(localFileSystem: LocalFileSystem): Set<PathRuleFileSystem> =
            setOf(localFileSystem)

        /** 로컬 화면의 이름 제약을 정하는 파일 시스템 집합. 로컬 화면은 로컬 경로만 다룬다. */
        @Provides @LocalScreenFileSystems
        fun provideLocalScreenNameRuleFileSystems(localFileSystem: LocalFileSystem): Set<NameRuleFileSystem> =
            setOf(localFileSystem)

        /** 원격 화면이 탐색하는 파일 시스템 집합. 원격 화면은 등록된 모든 경로 종류를 다룬다(원격 경로와 로컬 경로). */
        @Provides @RemoteScreenFileSystems
        fun provideRemoteScreenNavigableFileSystems(fileSystems: Set<@JvmSuppressWildcards NavigableFileSystem>): Set<NavigableFileSystem> =
            fileSystems

        /** 원격 화면의 경로 규칙을 정하는 파일 시스템 집합. 원격 화면은 등록된 모든 경로 종류를 다룬다(원격 경로와 로컬 경로). */
        @Provides @RemoteScreenFileSystems
        fun provideRemoteScreenPathRuleFileSystems(fileSystems: Set<@JvmSuppressWildcards PathRuleFileSystem>): Set<PathRuleFileSystem> =
            fileSystems

        /** 원격 화면의 이름 제약을 정하는 파일 시스템 집합. 원격 화면은 등록된 모든 경로 종류를 다룬다(원격 경로와 로컬 경로). */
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

        /**
         * 압축 파일에 넣을 로컬 항목을 고르는 화면의 탐색. 로컬 목록과 같은 파일 시스템을 다루지만 따로 둔다 — 고르는 동안 로컬 목록의 경로·목록이 바뀌지 않도록.
         * 고르는 화면은 열 때마다 시작 폴더로 이동해(새 목록 요청) 이전에 열었을 때의 목록을 쓰지 않는다.
         */
        // 목록 Flow를 appScope에서 공유하므로 화면마다 만들면 그 공유 코루틴이 하나씩 남는다 — 싱글턴으로 둔다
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
        fun provideRemoteRootNavigator(@RemoteNavigator nav: FileNavigatorRepository): RemoteRootNavigator = FtpRootNavigator(nav)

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

        /** 이름 충돌 판정의 이름 비교 규칙. 충돌 판정은 두 화면의 목적지(다운로드는 로컬, 업로드는 원격)를 모두 다루므로 등록된 모든 파일 시스템에서 고른다. */
        @Provides @Singleton
        fun provideStorageNameMatching(fileSystems: Set<@JvmSuppressWildcards NameMatchFileSystem>): StorageNameMatching =
            FileSystemNameMatching(fileSystems)
    }
}
