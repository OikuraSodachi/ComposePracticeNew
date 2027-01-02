package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.model.OperationNotice
import com.todokanai.composepracticenew.model.PreferenceFailure
import com.todokanai.composepracticenew.model.RemoteStorageReset
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.OperationQuestionRepository
import com.todokanai.composepracticenew.repository.ConnectAttemptListener
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.repository.ConnectFailureAlertRepository
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.FileInfoRepository
import com.todokanai.composepracticenew.repository.FileLauncher
import com.todokanai.composepracticenew.repository.FileSearchRepository
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.FolderEntryNamesRepository
import com.todokanai.composepracticenew.repository.PathNavigator
import com.todokanai.composepracticenew.repository.PreferenceFailureRepository
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.OperationNoticeRepository
import com.todokanai.composepracticenew.repository.ProgressRepository
import com.todokanai.composepracticenew.repository.RemoteConnectionController
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import com.todokanai.composepracticenew.repository.RemoteFileMutationRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.RemoteRootNavigator
import com.todokanai.composepracticenew.repository.RemoteSessionProvider
import com.todokanai.composepracticenew.repository.RemoteStorageRepository
import com.todokanai.composepracticenew.repository.RemoteStorageResetRepository
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureReporter
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureRepository
import com.todokanai.composepracticenew.repository.NotificationSettingsRepository
import com.todokanai.composepracticenew.repository.SortPreferenceRepository
import com.todokanai.composepracticenew.repository.TransferLimitRepository
import com.todokanai.composepracticenew.repository.StorageNameMatching
import com.todokanai.composepracticenew.repository.StorageNameRules
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.repository.StorageVolumeLoader
import com.todokanai.composepracticenew.repository.StorageVolumeRepository
import com.todokanai.composepracticenew.usecase.AllFilesAccessUseCase
import com.todokanai.composepracticenew.usecase.NotificationSettingsUseCase
import com.todokanai.composepracticenew.usecase.TransferLimitUseCase
import com.todokanai.composepracticenew.usecase.CancelOperationUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.OperationQuestionUseCase
import com.todokanai.composepracticenew.usecase.ConnectFailureReportUseCase
import com.todokanai.composepracticenew.usecase.FileInfoUseCase
import com.todokanai.composepracticenew.usecase.FileSearchUseCase
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.LoadStorageListUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import com.todokanai.composepracticenew.usecase.OpenFileUseCase
import com.todokanai.composepracticenew.usecase.ArchiveViewUseCase
import com.todokanai.composepracticenew.usecase.ArchiveAddUseCase
import com.todokanai.composepracticenew.usecase.ArchiveEditUseCase
import com.todokanai.composepracticenew.usecase.ArchiveCopyUseCase
import com.todokanai.composepracticenew.usecase.NoticeDeliveryUseCase
import com.todokanai.composepracticenew.repository.ArchiveAddRepository
import com.todokanai.composepracticenew.repository.ArchiveModifiability
import com.todokanai.composepracticenew.repository.ArchiveEditRepository
import com.todokanai.composepracticenew.repository.ArchiveEntryCopyRepository
import com.todokanai.composepracticenew.repository.ArchiveContentRepository
import com.todokanai.composepracticenew.usecase.ProgressUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionDropUseCase
import com.todokanai.composepracticenew.usecase.RemoteSessionCheckUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionUseCase
import com.todokanai.composepracticenew.usecase.RemoteDisconnectUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageWriteFailureReportUseCase
import com.todokanai.composepracticenew.usecase.SortModeUseCase
import com.todokanai.composepracticenew.usecase.StorageVolumeUseCase
import com.todokanai.composepracticenew.usecase.UploadConflictCheckUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {

    @Provides
    fun provideOpenFileUseCase(nav: PathNavigator, launcher: FileLauncher, notices: OperationNoticeReporter) =
        OpenFileUseCase(nav, launcher, notices)

    @Provides
    fun provideArchiveViewUseCase(repo: ArchiveContentRepository) = ArchiveViewUseCase(repo)

    @Provides
    fun provideArchiveCopyUseCase(orchestrator: FileOperationOrchestrator, repo: ArchiveEntryCopyRepository) = ArchiveCopyUseCase(orchestrator, repo)

    @Provides
    fun provideArchiveAddUseCase(orchestrator: FileOperationOrchestrator, repo: ArchiveAddRepository, modifiability: ArchiveModifiability) =
        ArchiveAddUseCase(orchestrator, repo, modifiability)

    @Provides
    fun provideArchiveEditUseCase(orchestrator: FileOperationOrchestrator, notices: OperationNoticeReporter, repo: ArchiveEditRepository, modifiability: ArchiveModifiability) =
        ArchiveEditUseCase(orchestrator, notices, repo, modifiability)

    @Provides
    fun provideFileInfoUseCase(repo: FileInfoRepository, paths: StoragePathRules) =
        FileInfoUseCase(repo, paths)

    @Provides
    fun provideFileSearchUseCase(repo: FileSearchRepository, storage: StorageVolumeRepository, nav: PathNavigator, paths: StoragePathRules) =
        FileSearchUseCase(repo, storage, nav, paths)

    @Provides
    fun provideLoadStorageListUseCase(loader: StorageVolumeLoader) =
        LoadStorageListUseCase(loader)

    @Provides
    fun provideFileNavigatorUseCase(nav: FileNavigatorRepository, paths: StoragePathRules) =
        FileNavigatorUseCase(nav, paths)

    @Provides @ArchivePickerNavigator
    fun provideArchivePickerNavigatorUseCase(@ArchivePickerNavigator nav: FileNavigatorRepository, paths: StoragePathRules) =
        FileNavigatorUseCase(nav, paths)

    @Provides @RemoteNavigator
    fun provideRemoteFileNavigatorUseCase(@RemoteNavigator nav: FileNavigatorRepository, @RemoteNavigator paths: StoragePathRules) =
        FileNavigatorUseCase(nav, paths)

    @Provides
    fun provideRemoteStorageUseCase(repo: RemoteStorageRepository) = RemoteStorageUseCase(repo)

    @Provides
    fun provideStorageVolumeUseCase(repo: StorageVolumeRepository) =
        StorageVolumeUseCase(repo)

    @Provides
    fun provideSortModeUseCase(repo: SortPreferenceRepository) =
        SortModeUseCase(repo)

    @Provides
    fun providePreferenceFailureUseCase(repo: PreferenceFailureRepository): NoticeDeliveryUseCase<PreferenceFailure> =
        NoticeDeliveryUseCase(repo)

    @Provides
    fun provideConnectionLossNoticeUseCase(repo: ConnectionLossNoticeRepository): NoticeDeliveryUseCase<ConnectionLossNotice> =
        NoticeDeliveryUseCase(repo)

    @Provides
    fun provideConnectFailureAlertUseCase(repo: ConnectFailureAlertRepository): NoticeDeliveryUseCase<ConnectFailureAlert> =
        NoticeDeliveryUseCase(repo)

    @Provides
    fun provideConnectFailureReportUseCase(reporter: ConnectFailureAlertReporter) =
        ConnectFailureReportUseCase(reporter)

    @Provides
    fun provideRemoteStorageWriteFailureAlertUseCase(repo: RemoteStorageWriteFailureRepository): NoticeDeliveryUseCase<RemoteStorageWriteFailureAlert> =
        NoticeDeliveryUseCase(repo)

    @Provides
    fun provideRemoteStorageResetUseCase(repo: RemoteStorageResetRepository): NoticeDeliveryUseCase<RemoteStorageReset> =
        NoticeDeliveryUseCase(repo)

    @Provides
    fun provideRemoteStorageWriteFailureReportUseCase(reporter: RemoteStorageWriteFailureReporter) =
        RemoteStorageWriteFailureReportUseCase(reporter)

    @Provides
    fun provideProgressUseCase(repo: ProgressRepository) =
        ProgressUseCase(repo)

    @Provides
    fun provideOperationNoticeUseCase(repo: OperationNoticeRepository): NoticeDeliveryUseCase<OperationNotice> =
        NoticeDeliveryUseCase(repo)

    @Provides
    fun provideRemoteConnectionStateUseCase(repo: RemoteConnectionRepository) =
        RemoteConnectionStateUseCase(repo)

    @Provides
    fun provideRemoteDisconnectUseCase(controller: RemoteConnectionController) =
        RemoteDisconnectUseCase(controller)

    @Provides
    fun provideRemoteConnectionDropUseCase(controller: RemoteConnectionController) =
        RemoteConnectionDropUseCase(controller)

    @Provides
    fun provideRemoteConnectionUseCase(
        controller: RemoteConnectionController,
        rootNavigator: RemoteRootNavigator,
        attemptListener: ConnectAttemptListener
    ) = RemoteConnectionUseCase(controller, rootNavigator, attemptListener)

    @Provides
    fun provideAllFilesAccessUseCase(notices: OperationNoticeReporter) = AllFilesAccessUseCase(notices)

    @Provides
    fun provideNotificationSettingsUseCase(repo: NotificationSettingsRepository, notices: OperationNoticeReporter) =
        NotificationSettingsUseCase(repo, notices)

    @Provides
    fun provideTransferLimitUseCase(repo: TransferLimitRepository) = TransferLimitUseCase(repo)

    @Provides
    fun provideRemoteSessionCheckUseCase(connection: RemoteConnectionRepository, notices: OperationNoticeReporter) =
        RemoteSessionCheckUseCase(connection, notices)

    @Provides
    fun provideConflictCheckUseCase(notices: OperationNoticeReporter, nameMatching: StorageNameMatching) =
        ConflictCheckUseCase(notices, nameMatching)

    @Provides
    fun provideUploadConflictCheckUseCase(conflictCheck: ConflictCheckUseCase, sourceInfo: FolderEntryNamesRepository, nameMatching: StorageNameMatching) =
        UploadConflictCheckUseCase(conflictCheck, sourceInfo, nameMatching)

    @Provides
    fun provideOperationQuestionUseCase(questions: OperationQuestionRepository) =
        OperationQuestionUseCase(questions)

    @Provides
    fun provideCancelOperationUseCase(orchestrator: FileOperationOrchestrator) =
        CancelOperationUseCase(orchestrator)

    @Provides
    fun provideLocalFileOperationUseCase(
        orchestrator: FileOperationOrchestrator,
        notices: OperationNoticeReporter,
        fileActionRepo: FileActionRepository,
        nameRules: StorageNameRules,
        paths: StoragePathRules
    ) = LocalFileOperationUseCase(orchestrator, notices, fileActionRepo, FileNameUseCase(nameRules), paths)

    @Provides
    fun provideRemoteFileOperationUseCase(
        orchestrator: FileOperationOrchestrator,
        notices: OperationNoticeReporter,
        transferRepo: RemoteFileTransferRepository,
        mutationRepo: RemoteFileMutationRepository,
        sessions: RemoteSessionProvider,
        @RemoteNavigator nameRules: StorageNameRules
    ) = RemoteFileOperationUseCase(orchestrator, notices, transferRepo, mutationRepo, sessions, FileNameUseCase(nameRules))
}
