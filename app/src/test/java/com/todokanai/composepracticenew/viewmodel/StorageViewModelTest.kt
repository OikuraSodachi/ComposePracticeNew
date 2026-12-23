package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.FakeConnectionRepository
import com.todokanai.composepracticenew.FakeNavigator
import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.RemoteStorageItem as DomainRemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageStoreFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import com.todokanai.composepracticenew.model.StorageVolumeInfo
import com.todokanai.composepracticenew.repository.ConnectAttemptListener
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.repository.RemoteConnectionController
import com.todokanai.composepracticenew.repository.RemoteRootNavigator
import com.todokanai.composepracticenew.repository.RemoteStorageRepository
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureReporter
import com.todokanai.composepracticenew.repository.StorageVolumeRepository
import com.todokanai.composepracticenew.ui.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem
import com.todokanai.composepracticenew.ui.model.remoteStorageListFailureTextOf
import com.todokanai.composepracticenew.usecase.ConnectFailureReportUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageWriteFailureReportUseCase
import com.todokanai.composepracticenew.usecase.StorageVolumeUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StorageViewModelTest {

    private val storages = ScriptedRemoteStorages()
    private val cause = RuntimeException()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `목록 읽기에 실패하면 마지막으로 읽은 목록을 남기고 실패 이유를 보이며, 다시 읽으면 실패를 지운다`() = runTest(UnconfinedTestDispatcher()) {
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        storages.listing.emit(RemoteStorageListing.Loaded(listOf(item.toDomain())))
        storages.listing.emit(RemoteStorageListing.Failed(RemoteStorageStoreFailure.DISK_IO, cause))
        assertEquals(diskIoFailed, viewModel.uiState.value.remoteStorageList)
        assertEquals(listOf(item), viewModel.uiState.value.lastLoadedRemoteStorageList)

        storages.listing.emit(RemoteStorageListing.Loaded(emptyList()))
        assertEquals(StorageViewModel.RemoteStorageListDisplay.Loaded(emptyList()), viewModel.uiState.value.remoteStorageList)
        assertEquals(emptyList<RemoteStorageItem>(), viewModel.uiState.value.lastLoadedRemoteStorageList)
    }

    @Test
    fun `다시 구독하면 저장소가 목록을 내보내기 전에도 마지막 목록을 남긴다`() = runTest(UnconfinedTestDispatcher()) {
        val viewModel = leftAfterLoadingAndStoreNotYetRelisted(listOf(item))
        val seen = mutableListOf<StorageViewModel.UiState>()
        backgroundScope.launch { viewModel.uiState.collect { seen += it } }

        val loaded = StorageViewModel.UiState(
            remoteStorageList = StorageViewModel.RemoteStorageListDisplay.Loaded(listOf(item)),
            lastLoadedRemoteStorageList = listOf(item)
        )
        assertEquals(listOf(loaded), seen)
    }

    @Test
    fun `다시 구독한 뒤 첫 읽기가 실패해도 마지막 목록을 남기고 실패 이유를 보인다`() = runTest(UnconfinedTestDispatcher()) {
        val viewModel = leftAfterLoadingAndStoreNotYetRelisted(listOf(item))
        backgroundScope.launch { viewModel.uiState.collect {} }

        storages.listing.emit(RemoteStorageListing.Failed(RemoteStorageStoreFailure.DISK_IO, cause))

        assertEquals(diskIoFailed, viewModel.uiState.value.remoteStorageList)
        assertEquals(listOf(item), viewModel.uiState.value.lastLoadedRemoteStorageList)
    }

    @Test
    fun `저장소를 여는 동안에는 원격 서버를 삭제하지 않는다`() {
        val viewModel = viewModel(controller = NeverFinishingConnection())

        viewModel.opening.openRemoteStorage(item)
        viewModel.remoteStorageEditor.delete(item)

        assertEquals(emptyList<Long>(), storages.deleted)
    }

    private val diskIoFailed = StorageViewModel.RemoteStorageListDisplay.Failed(remoteStorageListFailureTextOf(RemoteStorageStoreFailure.DISK_IO))

    private suspend fun TestScope.leftAfterLoadingAndStoreNotYetRelisted(items: List<RemoteStorageItem>): StorageViewModel {
        val viewModel = viewModel()
        val screen = backgroundScope.launch { viewModel.uiState.collect {} }
        storages.listing.emit(RemoteStorageListing.Loaded(items.map { it.toDomain() }))
        screen.cancel()
        advanceTimeBy(5_001)
        assertEquals(0, storages.listing.subscriptionCount.value)
        storages.listing.resetReplayCache()
        return viewModel
    }

    private val item = RemoteStorageItem(
        id = 1, name = "server", address = "host", port = 21, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("UTF-8")
    )

    private fun viewModel(
        connection: FakeConnectionRepository = FakeConnectionRepository(),
        controller: RemoteConnectionController = connection,
    ) = StorageViewModel(
        storageVolumeUseCase = StorageVolumeUseCase(NoVolumes),
        remoteStorageUseCase = RemoteStorageUseCase(storages),
        remoteConnectionUseCase = RemoteConnectionUseCase(controller, NoOpRootNavigator, NoOpAttemptListener),
        connectionStateUseCase = RemoteConnectionStateUseCase(connection),
        localNavigator = FakeNavigator().let { FileNavigatorUseCase(it, it) },
        connectFailureReportUseCase = ConnectFailureReportUseCase(NoOpFailureAlerts),
        writeFailureReportUseCase = RemoteStorageWriteFailureReportUseCase(object : RemoteStorageWriteFailureReporter {
            override fun report(alert: RemoteStorageWriteFailureAlert) {}
        }),
    )

    private class ScriptedRemoteStorages : RemoteStorageRepository {
        val listing = MutableSharedFlow<RemoteStorageListing>(replay = 1).apply { tryEmit(RemoteStorageListing.Loaded(emptyList())) }
        val deleted = mutableListOf<Long>()

        override fun getAll() = listing
        override suspend fun insert(item: DomainRemoteStorageItem) = RemoteStorageWriteResult.Written
        override suspend fun delete(item: DomainRemoteStorageItem): RemoteStorageWriteResult {
            deleted += item.id
            return RemoteStorageWriteResult.Written
        }
    }

    private class NeverFinishingConnection : RemoteConnectionController by FakeConnectionRepository() {
        override suspend fun connect(item: DomainRemoteStorageItem): ConnectResult = awaitCancellation()
    }

    private object NoVolumes : StorageVolumeRepository {
        override val storageList = MutableStateFlow(emptyList<StorageVolumeInfo>())
    }

    private object NoOpRootNavigator : RemoteRootNavigator {
        override suspend fun navigateToRoot(item: DomainRemoteStorageItem) {}
    }

    private object NoOpFailureAlerts : ConnectFailureAlertReporter {
        override fun report(alert: ConnectFailureAlert) {}
    }

    private object NoOpAttemptListener : ConnectAttemptListener {
        override fun connectionStarted() {}
    }
}
