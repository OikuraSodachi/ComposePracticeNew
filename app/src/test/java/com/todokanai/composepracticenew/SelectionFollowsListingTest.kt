package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.usecase.ArchiveCopyUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase
import com.todokanai.composepracticenew.usecase.RemoteSessionCheckUseCase
import com.todokanai.composepracticenew.usecase.UploadConflictCheckUseCase
import com.todokanai.composepracticenew.viewmodel.FileTransferCoordinatorViewModel
import com.todokanai.composepracticenew.viewmodel.LocalSelectionActions
import com.todokanai.composepracticenew.viewmodel.zipOnlySelectionActionRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.todokanai.composepracticenew.model.FileHolderItem as DomainFileHolderItem

@OptIn(ExperimentalCoroutinesApi::class)
class SelectionFollowsListingTest {

    private val operationScope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val localNav = FakeNavigator()
    private val remoteNav = FakeNavigator()
    private lateinit var viewModel: FileTransferCoordinatorViewModel

    private val request = ListingRequest("/local", 1L)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = createViewModel()
    }

    @After
    fun tearDown() {
        operationScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `다시 조회한 목록에 없는 항목은 선택에서 빠지고 남은 항목은 새 값을 갖는다`() {
        viewModel.localEditor.startMultiSelect(item("/local/a.txt", StorageKind.LOCAL))
        viewModel.localEditor.add(item("/local/b.txt", StorageKind.LOCAL))

        localNav.directoryListing.value = loaded(domainItem("/local/b.txt", sizeBytes = 7L), domainItem("/local/c.txt"))

        val state = viewModel.localSelection.value
        assertTrue(state is SelectionState.MultiSelect)
        assertEquals(listOf("/local/b.txt"), state.selected.map { it.path })
        assertEquals(7L, state.selected.single().sizeBytes)
    }

    @Test
    fun `가능한 작업은 바뀐 선택을 따라간다`() {
        viewModel.localEditor.startMultiSelect(item("/local/a.zip", StorageKind.LOCAL))
        assertTrue(viewModel.localSelectionActions.value.canUnzip)

        viewModel.localEditor.add(item("/local/b.txt", StorageKind.LOCAL))
        assertFalse(viewModel.localSelectionActions.value.canUnzip)

        viewModel.localEditor.remove(item("/local/b.txt", StorageKind.LOCAL))
        assertTrue(viewModel.localSelectionActions.value.canUnzip)

        viewModel.localEditor.reset()
        assertEquals(LocalSelectionActions.None, viewModel.localSelectionActions.value)
    }

    @Test
    fun `선택한 항목이 모두 사라져도 다중 선택은 유지한다`() {
        viewModel.localEditor.startMultiSelect(item("/local/a.txt", StorageKind.LOCAL))

        localNav.directoryListing.value = loaded(domainItem("/local/c.txt"))

        assertEquals(SelectionState.MultiSelect(emptyList()), viewModel.localSelection.value)
    }

    @Test
    fun `다시 조회하는 중에는 선택을 그대로 둔다`() {
        val a = item("/local/a.txt", StorageKind.LOCAL)
        viewModel.localEditor.startMultiSelect(a)

        localNav.directoryListing.value = DirectoryListing.Loading(request.copy(generation = 2L), stale = loaded())

        assertEquals(SelectionState.MultiSelect(listOf(a)), viewModel.localSelection.value)
    }

    @Test
    fun `다시 조회에 실패하면 다중 선택을 끝낸다`() {
        viewModel.localEditor.startMultiSelect(item("/local/a.txt", StorageKind.LOCAL))

        localNav.directoryListing.value = DirectoryListing.Failed(request, failure = null)

        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `목록이 없어지면 다중 선택을 끝낸다`() {
        val a = item("/local/a.txt", StorageKind.LOCAL)
        localNav.directoryListing.value = loaded(domainItem("/local/a.txt"))
        viewModel.localEditor.startMultiSelect(a)

        localNav.directoryListing.value = DirectoryListing.NoPath

        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `전송 대기 중에는 목록이 바뀌어도 대기 목록을 그대로 둔다`() {
        val x = item("ftp://h/r/x.txt", StorageKind.REMOTE)
        viewModel.remoteEditor.startMultiSelect(x)
        viewModel.enterDownloadMode()

        localNav.directoryListing.value = loaded(domainItem("/local/c.txt"))
        localNav.directoryListing.value = DirectoryListing.Failed(request, failure = null)

        assertEquals(SelectionState.Receiving(SelectMode.Download(listOf(x))), viewModel.localSelection.value)
    }

    @Test
    fun `원격 목록 조회에 실패하면 원격 다중 선택만 끝낸다`() {
        val a = item("/local/a.txt", StorageKind.LOCAL)
        viewModel.remoteEditor.startMultiSelect(item("ftp://h/r/x.txt", StorageKind.REMOTE))
        viewModel.localEditor.startMultiSelect(a)

        remoteNav.directoryListing.value = DirectoryListing.Failed(ListingRequest("ftp://h/r", 1L), failure = null)

        assertEquals(SelectionState.Default, viewModel.remoteSelection.value)
        assertEquals(SelectionState.MultiSelect(listOf(a)), viewModel.localSelection.value)
    }

    @Test
    fun `작업 목적지 확인 중에는 목록이 바뀌어도 선택을 그대로 둔다`() {
        val a = item("/local/a.txt", StorageKind.LOCAL)
        viewModel.localEditor.startMultiSelect(a)
        viewModel.enterLocalOperation(SelectMode.LocalOperation.Copy)

        localNav.directoryListing.value = loaded(domainItem("/local/other/x.txt"))
        localNav.directoryListing.value = DirectoryListing.Failed(request, failure = null)

        assertEquals(SelectionState.Operation(SelectMode.LocalOperation.Copy, listOf(a)), viewModel.localSelection.value)
    }

    @Test
    fun `원격 다중 선택도 원격 목록에 맞춘다`() {
        viewModel.remoteEditor.startMultiSelect(item("ftp://h/r/x.txt", StorageKind.REMOTE))
        viewModel.localEditor.startMultiSelect(item("/local/a.txt", StorageKind.LOCAL))

        remoteNav.directoryListing.value = loaded(domainItem("ftp://h/r/y.txt"))

        assertEquals(SelectionState.MultiSelect(emptyList()), viewModel.remoteSelection.value)
        assertEquals(listOf("/local/a.txt"), viewModel.localSelection.value.selected.map { it.path })
    }

    private fun createViewModel(): FileTransferCoordinatorViewModel {
        val notices = RecordingOperationNotices()
        val connection = FakeConnectionRepository()
        val orchestrator = FileOperationOrchestrator(NoOpNotifier, RecordingProgressReporter(), notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, operationScope)
        return FileTransferCoordinatorViewModel(
            FileNavigatorUseCase(localNav, localNav),
            FileNavigatorUseCase(remoteNav, remoteNav),
            RemoteFileOperationUseCase(orchestrator, notices, RecordingTransferRepository(), NoOpMutationRepository, ConnectedSessionProvider, FileNameUseCase(NoStorageNameRules)),
            UploadConflictCheckUseCase(ConflictCheckUseCase(notices, ExactNameMatching), FakeFolderEntryNamesRepository(), ExactNameMatching),
            RemoteConnectionStateUseCase(connection),
            RemoteSessionCheckUseCase(connection, notices),
            ArchiveCopyUseCase(orchestrator, RecordingArchiveCopyRepository()),
            zipOnlySelectionActionRules(orchestrator, notices, FileNavigatorUseCase(localNav, localNav))
        )
    }

    private fun loaded(vararg items: DomainFileHolderItem) = DirectoryListing.Loaded(request, items.toList(), unreadable = emptyList())

    private fun domainItem(path: String, sizeBytes: Long? = null) =
        DomainFileHolderItem(path = path, isDirectory = false, name = path.substringAfterLast('/'), sizeBytes = sizeBytes, lastModifiedMillis = 0L)

    private fun item(path: String, storage: StorageKind) =
        FileHolderItem(path = path, isDirectory = false, name = path.substringAfterLast('/'), size = "", lastModified = "", sizeBytes = null, lastModifiedMillis = 0L, storage = storage)
}
