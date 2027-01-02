package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.RemoteConnectionState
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransferSelectionTransitionTest {

    private val operationScope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val connection = FakeConnectionRepository()
    private val notices = RecordingOperationNotices()
    private val folderEntries = FakeFolderEntryNamesRepository()
    private lateinit var viewModel: FileTransferCoordinatorViewModel

    private val localA = item("/local/a.txt", StorageKind.LOCAL)
    private val localB = item("/local/b.txt", StorageKind.LOCAL)
    private val remoteX = item("ftp://h/r/x.txt", StorageKind.REMOTE)
    private val remoteY = item("ftp://h/r/y.txt", StorageKind.REMOTE)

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
    fun `로컬에 선택이 남아 있어도 다운로드 목적지 화면에는 대기 목록만 있다`() {
        viewModel.localEditor.startMultiSelect(localA)
        viewModel.localEditor.add(localB)
        viewModel.enterLocalOperation(SelectMode.LocalOperation.Copy)
        viewModel.remoteEditor.startMultiSelect(remoteX)

        viewModel.enterDownloadMode()

        assertEquals(SelectionState.Receiving(SelectMode.Download(listOf(remoteX))), viewModel.localSelection.value)
        assertEquals(emptyList<FileHolderItem>(), viewModel.localSelection.value.selected)
        assertEquals(SelectionState.Default, viewModel.remoteSelection.value)
    }

    @Test
    fun `원격에 선택이 남아 있어도 업로드 목적지 화면에는 대기 목록만 있다`() {
        viewModel.remoteEditor.startMultiSelect(remoteX)
        viewModel.remoteEditor.add(remoteY)
        viewModel.localEditor.startMultiSelect(localA)

        viewModel.enterUploadMode()

        assertEquals(SelectionState.Receiving(SelectMode.Upload(listOf(localA))), viewModel.remoteSelection.value)
        assertEquals(emptyList<FileHolderItem>(), viewModel.remoteSelection.value.selected)
        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `다운로드 목적지 확인을 취소하면 대기 목록도 사라진다`() {
        enterDownload(remoteX)

        viewModel.localEditor.reset()

        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `업로드 목적지 확인을 취소하면 대기 목록도 사라진다`() {
        viewModel.localEditor.startMultiSelect(localA)
        viewModel.enterUploadMode()

        viewModel.remoteEditor.reset()

        assertEquals(SelectionState.Default, viewModel.remoteSelection.value)
    }

    @Test
    fun `로컬 화면에 있는 동안 원격 세션이 끊기면 다운로드 대기 목록이 사라진다`() {
        enterDownload(remoteX)

        connection.connectionState.value = RemoteConnectionState.Lost

        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `원격 세션이 끊기면 원격 화면의 선택과 업로드 대기 목록이 사라진다`() {
        viewModel.localEditor.startMultiSelect(localA)
        viewModel.enterUploadMode()

        connection.connectionState.value = RemoteConnectionState.Lost

        assertEquals(SelectionState.Default, viewModel.remoteSelection.value)
    }

    @Test
    fun `압축 파일 항목 복사로 들어가면 로컬 화면의 선택을 버리고 고른 항목만 기다린다`() {
        viewModel.localEditor.startMultiSelect(localA)

        viewModel.enterArchiveCopy(archiveSelection)

        assertEquals(SelectionState.Receiving(SelectMode.ArchiveCopy(archiveSelection)), viewModel.localSelection.value)
    }

    @Test
    fun `원격 세션이 끊겨도 압축 파일 항목 복사 대기는 남는다`() {
        viewModel.enterArchiveCopy(archiveSelection)

        connection.connectionState.value = RemoteConnectionState.Lost

        assertEquals(SelectionState.Receiving(SelectMode.ArchiveCopy(archiveSelection)), viewModel.localSelection.value)
    }

    @Test
    fun `원격 세션이 끊겨도 로컬 화면의 선택과 작업 상태는 남는다`() {
        viewModel.localEditor.startMultiSelect(localA)
        viewModel.enterLocalOperation(SelectMode.LocalOperation.Move)

        connection.connectionState.value = RemoteConnectionState.Lost

        assertEquals(SelectionState.Operation(SelectMode.LocalOperation.Move, listOf(localA)), viewModel.localSelection.value)
    }

    @Test
    fun `앱이 연결을 종료하면 다운로드 대기 목록이 남는다`() {
        enterDownload(remoteX)

        connection.connectionState.value = RemoteConnectionState.Disconnected

        assertEquals(SelectionState.Receiving(SelectMode.Download(listOf(remoteX))), viewModel.localSelection.value)
    }

    @Test
    fun `로컬에 꺼낼 선택이 없으면 업로드 확인 단계로 들어가지 않고 원격 화면을 바꾸지 않는다`() {
        viewModel.remoteEditor.startMultiSelect(remoteX)

        assertFalse(viewModel.enterUploadMode())

        assertEquals(SelectionState.MultiSelect(listOf(remoteX)), viewModel.remoteSelection.value)
    }

    @Test
    fun `원격에 꺼낼 선택이 없으면 다운로드 확인 단계로 들어가지 않고 로컬 화면을 바꾸지 않는다`() {
        viewModel.localEditor.startMultiSelect(localA)

        assertFalse(viewModel.enterDownloadMode())

        assertEquals(SelectionState.MultiSelect(listOf(localA)), viewModel.localSelection.value)
    }

    @Test
    fun `로컬 선택을 모두 해제했으면 업로드 확인 단계로 들어가지 않는다`() {
        viewModel.localEditor.startMultiSelect(localA)
        viewModel.localEditor.remove(localA)

        assertFalse(viewModel.enterUploadMode())

        assertEquals(SelectionState.Default, viewModel.remoteSelection.value)
    }

    @Test
    fun `연결한 적이 없으면 업로드 진입을 거부하고 알리며 로컬 선택은 그대로 둔다`() {
        connection.connectionState.value = RemoteConnectionState.Disconnected
        viewModel.localEditor.startMultiSelect(localA)

        assertFalse(viewModel.enterUploadMode())

        assertEquals(SelectionState.MultiSelect(listOf(localA)), viewModel.localSelection.value)
        assertEquals(SelectionState.Default, viewModel.remoteSelection.value)
        assertEquals(listOf(NoticeMessage.NoRemoteSession), notices.failures)
    }

    @Test
    fun `연결된 원격 세션이 있을 때만 원격 화면으로 갈 수 있다`() {
        assertTrue(viewModel.hasRemoteSession())

        connection.connectionState.value = RemoteConnectionState.Disconnected
        assertFalse(viewModel.hasRemoteSession())

        connection.connectionState.value = RemoteConnectionState.Lost
        assertFalse(viewModel.hasRemoteSession())
    }

    @Test
    fun `하단 원격 전환은 연결 상태를 따라 세션이 있을 때만 보인다`() {
        assertTrue(viewModel.remoteSwitchVisible.value)

        connection.connectionState.value = RemoteConnectionState.Lost
        assertFalse(viewModel.remoteSwitchVisible.value)

        connection.connectionState.value = RemoteConnectionState.Connected("nas")
        assertTrue(viewModel.remoteSwitchVisible.value)

        connection.connectionState.value = RemoteConnectionState.Disconnected
        assertFalse(viewModel.remoteSwitchVisible.value)
    }

    @Test
    fun `연결이 없을 때 만들어진 화면은 하단 원격 전환을 처음부터 보이지 않는다`() {
        connection.connectionState.value = RemoteConnectionState.Disconnected

        assertFalse(createViewModel().remoteSwitchVisible.value)
    }

    @Test
    fun `원격 선택을 모두 해제했으면 다운로드 확인 단계로 들어가지 않는다`() {
        viewModel.remoteEditor.startMultiSelect(remoteX)
        viewModel.remoteEditor.remove(remoteX)

        assertFalse(viewModel.enterDownloadMode())

        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `로컬 선택을 꺼내면 로컬 화면은 기본 모드로 돌아가고 원격 화면은 그대로다`() {
        viewModel.localEditor.startMultiSelect(localA)
        viewModel.enterLocalOperation(SelectMode.LocalOperation.Copy)
        viewModel.remoteEditor.startMultiSelect(remoteX)

        val submitted = viewModel.localEditor.submit()

        assertEquals(listOf(localA), submitted?.items)
        assertEquals(SelectionState.Default, viewModel.localSelection.value)
        assertEquals(SelectionState.MultiSelect(listOf(remoteX)), viewModel.remoteSelection.value)
    }

    @Test
    fun `원격 선택을 꺼내면 원격 화면은 기본 모드로 돌아가고 로컬 화면은 그대로다`() {
        viewModel.remoteEditor.startMultiSelect(remoteX)
        viewModel.localEditor.startMultiSelect(localA)

        val submitted = viewModel.remoteEditor.submit()

        assertEquals(listOf(remoteX), submitted?.items)
        assertEquals(SelectionState.Default, viewModel.remoteSelection.value)
        assertEquals(SelectionState.MultiSelect(listOf(localA)), viewModel.localSelection.value)
    }

    @Test
    fun `선택이 한 항목이면 그 항목을 꺼내고 기본 모드로 돌아간다`() {
        viewModel.localEditor.startMultiSelect(localA)

        val submitted = viewModel.localEditor.submitSingle()

        assertEquals(localA, submitted?.item)
        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `선택이 한 항목이 아니면 꺼내지 않고 선택을 그대로 둔다`() {
        viewModel.localEditor.startMultiSelect(localA)
        viewModel.localEditor.add(localB)

        val submitted = viewModel.localEditor.submitSingle()

        assertNull(submitted)
        assertEquals(SelectionState.MultiSelect(listOf(localA, localB)), viewModel.localSelection.value)
    }

    @Test
    fun `작업 목적지 확인 중에도 선택이 한 항목이면 그 항목을 꺼낸다`() {
        viewModel.localEditor.startMultiSelect(localA)
        viewModel.enterLocalOperation(SelectMode.LocalOperation.Copy)

        val submitted = viewModel.localEditor.submitSingle()

        assertEquals(localA, submitted?.item)
        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `기본 모드에서는 꺼낼 항목이 없다`() {
        assertNull(viewModel.localEditor.submitSingle())
        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `원격 선택이 한 항목이면 원격 화면만 기본 모드로 돌아가고 로컬 화면은 그대로다`() {
        viewModel.remoteEditor.startMultiSelect(remoteX)
        viewModel.localEditor.startMultiSelect(localA)

        val submitted = viewModel.remoteEditor.submitSingle()

        assertEquals(remoteX, submitted?.item)
        assertEquals(SelectionState.Default, viewModel.remoteSelection.value)
        assertEquals(SelectionState.MultiSelect(listOf(localA)), viewModel.localSelection.value)
    }

    @Test
    fun `원격 세션이 이미 끊긴 뒤에 만들어도 크래시 없이 기본 모드로 시작한다`() {
        connection.connectionState.value = RemoteConnectionState.Lost

        val (created, uncaught) = capturingUncaught { createViewModel() }

        assertEquals(emptyList<Throwable>(), uncaught)
        assertEquals(SelectionState.Default, created.localSelection.value)
        assertEquals(SelectionState.Default, created.remoteSelection.value)
    }

    private fun createViewModel(): FileTransferCoordinatorViewModel {
        val orchestrator = FileOperationOrchestrator(NoOpNotifier, RecordingProgressReporter(), notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, operationScope)
        return FileTransferCoordinatorViewModel(
            FakeNavigator().let { FileNavigatorUseCase(it, it) },
            FakeNavigator().let { FileNavigatorUseCase(it, it) },
            RemoteFileOperationUseCase(orchestrator, notices, RecordingTransferRepository(), NoOpMutationRepository, ConnectedSessionProvider, FileNameUseCase(NoStorageNameRules)),
            UploadConflictCheckUseCase(ConflictCheckUseCase(notices, ExactNameMatching), folderEntries, ExactNameMatching),
            RemoteConnectionStateUseCase(connection),
            RemoteSessionCheckUseCase(connection, notices),
            ArchiveCopyUseCase(orchestrator, RecordingArchiveCopyRepository()),
            zipOnlySelectionActionRules(orchestrator, notices, FakeNavigator().let { FileNavigatorUseCase(it, it) })
        )
    }

    private fun <T> capturingUncaught(block: () -> T): Pair<T, List<Throwable>> {
        val thread = Thread.currentThread()
        val previous = thread.uncaughtExceptionHandler
        val uncaught = mutableListOf<Throwable>()
        thread.uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, e -> uncaught += e }
        try {
            return block() to uncaught
        } finally {
            thread.uncaughtExceptionHandler = previous
        }
    }

    private fun enterDownload(item: FileHolderItem) {
        viewModel.remoteEditor.startMultiSelect(item)
        viewModel.enterDownloadMode()
    }

    private fun item(path: String, storage: StorageKind) =
        FileHolderItem(path = path, isDirectory = false, name = path.substringAfterLast('/'), size = "", lastModified = "", sizeBytes = null, lastModifiedMillis = 0L, storage = storage)
}
