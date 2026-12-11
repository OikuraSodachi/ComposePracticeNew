package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.FolderEntryNames
import com.todokanai.composepracticenew.model.ListingFailureReason
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.ui.model.ConflictResolution
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.NameCollisionGroup
import com.todokanai.composepracticenew.ui.model.PendingConflict
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.usecase.ArchiveCopyUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase
import com.todokanai.composepracticenew.usecase.RemoteSessionCheckUseCase
import com.todokanai.composepracticenew.usecase.UploadConflictCheckUseCase
import com.todokanai.composepracticenew.viewmodel.FileTransferCoordinatorViewModel
import com.todokanai.composepracticenew.viewmodel.UploadConfirmation
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.todokanai.composepracticenew.model.FileHolderItem as DomainFileHolderItem

/**
 * 다운로드·업로드 확인이 대상 폴더의 확인된 목록으로만 이름 충돌을 판정하고,
 * 목록을 확인하지 못했으면(조회 중·실패·이전 경로) 확인 없이 덮어쓰지 않도록 실행하지 않는지 검증하는 단위 테스트(#215).
 * 전송 저장소 가짜가 일시 중단하지 않으므로 Unconfined 스코프에서 작업이 호출 즉시 끝난다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TransferDestinationGuardTest {

    private val operationScope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val localNav = FakeNavigator()
    private val remoteNav = FakeNavigator()
    private val progressReporter = RecordingProgressReporter()

    private val notices = RecordingOperationNotices()

    /** 업로드 전 겹침 확인이 읽을 폴더 안 항목 이름. */
    private val folderEntries = FakeFolderEntryNamesRepository()

    /** 원격 세션 끊김을 테스트가 일으키는 연결 저장소. 연결된 상태로 시작한다. */
    private val connection = FakeConnectionRepository()
    private val transferRepo = RecordingTransferRepository()

    private val archiveCopyRepo = RecordingArchiveCopyRepository()
    private lateinit var viewModel: FileTransferCoordinatorViewModel
    private lateinit var localRequest: ListingRequest
    private lateinit var remoteRequest: ListingRequest

    private val upload = appItem("/local/a.txt")
    private val download = appItem("ftp://h/r/b.txt")

    /** 앞의 업로드를 확인하는 동안 들어오는 다음 업로드 항목. */
    private val other = appItem("/local/c.txt")

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val orchestrator = FileOperationOrchestrator(NoOpNotifier, progressReporter, notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, operationScope)
        val remoteOps = RemoteFileOperationUseCase(
            orchestrator,
            notices,
            transferRepo,
            NoOpMutationRepository,
            ConnectedSessionProvider,
            FileNameUseCase(NoStorageNameRules)
        )
        viewModel = FileTransferCoordinatorViewModel(
            FileNavigatorUseCase(localNav, localNav),
            FileNavigatorUseCase(remoteNav, remoteNav),
            remoteOps,
            UploadConflictCheckUseCase(ConflictCheckUseCase(notices, ExactNameMatching), folderEntries, ExactNameMatching),
            RemoteConnectionStateUseCase(connection),
            RemoteSessionCheckUseCase(connection, notices),
            ArchiveCopyUseCase(orchestrator, archiveCopyRepo)
        )
        localRequest = localNav.moveTo("/local")
        remoteRequest = remoteNav.moveTo("ftp://h/r")
    }

    @After
    fun tearDown() {
        operationScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `업로드 대상 목록 조회에 실패했으면 업로드하지 않고 알리며 대기 목록을 유지한다`() {
        remoteNav.directoryListing.value = DirectoryListing.Failed(remoteRequest, ListingFailureReason.UNREADABLE, IoResult.ItemFailed(FailureReason.IoFailed("550")))
        enterUpload()

        viewModel.confirmUpload()

        assertTrue(transferRepo.calls.isEmpty())
        assertEquals(listOf(NoticeMessage.DestinationUnverified), notices.failures)
        assertEquals(SelectionState.Receiving(SelectMode.Upload(listOf(upload))), viewModel.remoteSelection.value)
    }

    @Test
    fun `업로드 대상 목록을 조회하는 중이면 업로드하지 않는다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loading(remoteRequest)
        enterUpload()

        viewModel.confirmUpload()

        assertTrue(transferRepo.calls.isEmpty())
        assertEquals(listOf(NoticeMessage.DestinationUnverified), notices.failures)
    }

    @Test
    fun `목록이 아직 이전 경로의 것이면 업로드하지 않는다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(ListingRequest("ftp://h/old", 0L), emptyList(), unreadableCount = 0)
        enterUpload()

        viewModel.confirmUpload()

        assertTrue(transferRepo.calls.isEmpty())
        assertEquals(listOf(NoticeMessage.DestinationUnverified), notices.failures)
    }

    @Test
    fun `확인된 대상 목록에 같은 이름이 있으면 덮어쓰기 확인을 기다린다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, listOf(domainItem("ftp://h/r/a.txt")), unreadableCount = 0)
        enterUpload()

        viewModel.confirmUpload()

        assertTrue(transferRepo.calls.isEmpty())
        assertNotNull(viewModel.uploadConflict.value)
    }

    @Test
    fun `압축 파일 항목 복사를 확인하면 고른 항목을 지금 로컬 경로에 풀고 기본 모드로 돌아간다`() {
        viewModel.enterArchiveCopy(archiveSelection)

        viewModel.confirmLocalTransfer()

        assertEquals(listOf(archiveSelection to "/local"), archiveCopyRepo.calls)
        assertTrue(transferRepo.calls.isEmpty())
        assertEquals(SelectionState.Default, viewModel.localSelection.value)
    }

    @Test
    fun `확인된 대상 목록에 같은 이름이 없으면 업로드한다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        enterUpload()

        viewModel.confirmUpload()

        assertEquals(listOf("upload /local/a.txt"), transferRepo.calls)
        assertTrue(notices.failures.isEmpty())
    }

    @Test
    fun `함께 올리는 폴더 안 항목끼리 목적지에서 같은 이름이 될 수 있으면 올리지 않고 확인을 기다린다(#323)`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        folderEntries.entries = listOf(FolderEntryNames("photos", listOf("x.jpg", "x.jpg")))
        enterUpload()

        viewModel.confirmUpload()

        assertTrue(transferRepo.calls.isEmpty())
        assertEquals(PendingConflict(0, listOf(upload), emptyList(), listOf(NameCollisionGroup("photos", listOf("x.jpg", "x.jpg")))), viewModel.uploadConflict.value?.copy(id = 0))
    }

    @Test
    fun `함께 올리는 항목끼리의 겹침을 확인하고 계속하면 모두 올린다(#323)`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        folderEntries.entries = listOf(FolderEntryNames("photos", listOf("x.jpg", "x.jpg")))
        enterUpload()
        viewModel.confirmUpload()

        viewModel.resolveUploadConflict(viewModel.uploadConflict.value!!.id, ConflictResolution.OVERWRITE)

        assertEquals(listOf("upload /local/a.txt"), transferRepo.calls)
    }

    @Test
    fun `확인하는 동안 다음 업로드가 들어와도 앞의 업로드는 사라지지 않고 둘 다 올라간다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        val hold = CompletableDeferred<Unit>().also { folderEntries.hold = it }
        enterUpload()
        viewModel.confirmUpload()

        enterUpload(other)
        viewModel.confirmUpload()
        hold.complete(Unit)

        assertEquals(setOf("upload /local/a.txt", "upload /local/c.txt"), transferRepo.calls.toSet())
        assertEquals(2, transferRepo.calls.size)
    }

    @Test
    fun `확인하는 동안 다시 누른 확인은 같은 대기를 두 번 올리지 않는다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        val hold = CompletableDeferred<Unit>().also { folderEntries.hold = it }
        enterUpload()

        viewModel.confirmUpload()
        viewModel.confirmUpload()
        hold.complete(Unit)

        assertEquals(listOf("upload /local/a.txt"), transferRepo.calls)
    }

    @Test
    fun `충돌 확인을 취소하면 대기 목록을 돌려놓아 다시 확인할 수 있다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, listOf(domainItem("ftp://h/r/a.txt")), unreadableCount = 0)
        enterUpload()
        viewModel.confirmUpload()

        viewModel.resolveUploadConflict(viewModel.uploadConflict.value!!.id, ConflictResolution.CANCEL)

        assertEquals(SelectionState.Receiving(SelectMode.Upload(listOf(upload))), viewModel.remoteSelection.value)
        assertTrue(transferRepo.calls.isEmpty())
    }

    @Test
    fun `충돌 확인을 취소했을 때 다음 업로드가 원격 화면을 차지했으면 그대로 둔다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, listOf(domainItem("ftp://h/r/a.txt")), unreadableCount = 0)
        val hold = CompletableDeferred<Unit>().also { folderEntries.hold = it }
        enterUpload()
        viewModel.confirmUpload()
        enterUpload(other)
        hold.complete(Unit)

        viewModel.resolveUploadConflict(viewModel.uploadConflict.value!!.id, ConflictResolution.CANCEL)

        assertEquals(SelectionState.Receiving(SelectMode.Upload(listOf(other))), viewModel.remoteSelection.value)
        assertTrue(transferRepo.calls.isEmpty())
    }

    @Test
    fun `확인하는 동안 원격 세션이 끊기면 그 확인을 멈추고 올리지 않는다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        val hold = CompletableDeferred<Unit>().also { folderEntries.hold = it }
        enterUpload()
        viewModel.confirmUpload()

        connection.connectionState.value = RemoteConnectionState.Lost
        hold.complete(Unit)

        assertTrue(transferRepo.calls.isEmpty())
        assertNull(viewModel.uploadConflict.value)
        assertEquals(SelectionState.Default, viewModel.remoteSelection.value)
        assertNull(viewModel.uploadCheckId.value)
    }

    @Test
    fun `충돌 확인을 기다리는 동안 원격 세션이 끊기면 충돌을 버리고 올리지 않는다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, listOf(domainItem("ftp://h/r/a.txt")), unreadableCount = 0)
        enterUpload()
        viewModel.confirmUpload()
        assertNotNull(viewModel.uploadConflict.value)

        connection.connectionState.value = RemoteConnectionState.Lost

        assertNull(viewModel.uploadConflict.value)
        assertTrue(transferRepo.calls.isEmpty())
    }

    @Test
    fun `업로드 확인을 모두 버리면 충돌 확인을 기다리던 대기 목록을 돌려놓지 않는다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, listOf(domainItem("ftp://h/r/a.txt")), unreadableCount = 0)
        val restored = mutableListOf<SelectionState.Receiving<SelectMode.Upload>>()
        val confirmation = UploadConfirmation(
            operationScope,
            UploadConflictCheckUseCase(ConflictCheckUseCase(notices, ExactNameMatching), folderEntries, ExactNameMatching),
            FileNavigatorUseCase(remoteNav, remoteNav),
            restoreReceiving = { restored += it },
            upload = { _, _ -> },
        )
        confirmation.confirm(SelectionState.Receiving(SelectMode.Upload(listOf(upload))))
        assertNotNull(confirmation.conflict.value)

        confirmation.discardAll()

        assertNull(confirmation.conflict.value)
        assertEquals(emptyList<Any>(), restored)
    }

    @Test
    fun `확인하는 동안에만 확인 중으로 보인다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        val hold = CompletableDeferred<Unit>().also { folderEntries.hold = it }
        enterUpload()

        viewModel.confirmUpload()
        assertNotNull(viewModel.uploadCheckId.value)

        hold.complete(Unit)
        assertNull(viewModel.uploadCheckId.value)
    }

    @Test
    fun `확인을 멈추면 올리지 않고 대기 목록을 돌려놓는다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        val hold = CompletableDeferred<Unit>().also { folderEntries.hold = it }
        enterUpload()
        viewModel.confirmUpload()

        viewModel.cancelUploadCheck(viewModel.uploadCheckId.value!!)
        hold.complete(Unit)

        assertTrue(transferRepo.calls.isEmpty())
        assertNull(viewModel.uploadCheckId.value)
        assertEquals(SelectionState.Receiving(SelectMode.Upload(listOf(upload))), viewModel.remoteSelection.value)
    }

    @Test
    fun `확인을 멈추면 창이 가리키는 확인만 멈추고 다음 확인은 이어 간다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        val hold = CompletableDeferred<Unit>().also { folderEntries.hold = it }
        enterUpload()
        viewModel.confirmUpload()
        enterUpload(other)
        viewModel.confirmUpload()

        viewModel.cancelUploadCheck(viewModel.uploadCheckId.value!!)
        assertNotNull(viewModel.uploadCheckId.value)
        hold.complete(Unit)

        assertEquals(listOf("upload /local/c.txt"), transferRepo.calls)
        assertEquals(SelectionState.Receiving(SelectMode.Upload(listOf(upload))), viewModel.remoteSelection.value)
    }

    @Test
    fun `이미 멈춘 확인을 다시 멈추면 다음 확인을 멈추지 않는다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, emptyList(), unreadableCount = 0)
        val hold = CompletableDeferred<Unit>().also { folderEntries.hold = it }
        enterUpload()
        viewModel.confirmUpload()
        enterUpload(other)
        viewModel.confirmUpload()
        val first = viewModel.uploadCheckId.value!!

        viewModel.cancelUploadCheck(first)
        viewModel.cancelUploadCheck(first)
        hold.complete(Unit)

        assertEquals(listOf("upload /local/c.txt"), transferRepo.calls)
    }

    @Test
    fun `이미 처리한 충돌에 다시 답하면 다음 업로드의 충돌에 적용하지 않는다`() {
        remoteNav.directoryListing.value = DirectoryListing.Loaded(remoteRequest, listOf(domainItem("ftp://h/r/a.txt"), domainItem("ftp://h/r/c.txt")), unreadableCount = 0)
        enterUpload()
        viewModel.confirmUpload()
        enterUpload(other)
        viewModel.confirmUpload()
        val first = viewModel.uploadConflict.value!!.id

        viewModel.resolveUploadConflict(first, ConflictResolution.OVERWRITE)
        viewModel.resolveUploadConflict(first, ConflictResolution.OVERWRITE)

        assertEquals(listOf("upload /local/a.txt"), transferRepo.calls)
        assertEquals(listOf(other), viewModel.uploadConflict.value?.targets)
    }

    /** 로컬 다중 선택 목록([item] 하나)을 업로드 대기 목록으로 옮긴다. */
    private fun enterUpload(item: FileHolderItem = upload) {
        viewModel.startLocalMultiSelect(item)
        viewModel.enterUploadMode()
    }

    private fun appItem(path: String) =
        FileHolderItem(path = path, isDirectory = false, name = path.substringAfterLast('/'), size = "", lastModified = "", sizeBytes = null, lastModifiedMillis = 0L)

    private fun domainItem(path: String) =
        DomainFileHolderItem(path = path, isDirectory = false, name = path.substringAfterLast('/'), sizeBytes = 1L, lastModifiedMillis = 0L)
}
