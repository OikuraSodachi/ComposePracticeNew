package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.KnownSizeProgress
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.notification.intentId
import com.todokanai.composepracticenew.repository.ProgressRepository
import com.todokanai.composepracticenew.usecase.ProgressUseCase
import com.todokanai.composepracticenew.usecase.RemoteSessionCheckUseCase
import com.todokanai.composepracticenew.viewmodel.ProgressDialogViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressDialogVisibilityTest {

    private val progressRepo = MutableProgressRepository()
    private val connection = FakeConnectionRepository()

    private lateinit var viewModel: ProgressDialogViewModel

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = createViewModel()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `새 작업이 시작되면 가장 나중에 시작한 작업을 띄운다`() = runTest {
        backgroundScope.launch { viewModel.shownProgress.collect {} }
        progressRepo.setProgressState(1, uploadAt(30))
        awaitShownId(1)

        progressRepo.setProgressState(2, copyAt(0))

        awaitShownId(2)
    }

    @Test
    fun `닫으면 그 작업의 다이얼로그를 띄우지 않는다`() = runTest {
        backgroundScope.launch { viewModel.shownProgress.collect {} }
        progressRepo.setProgressState(1, uploadAt(30))
        awaitShownId(1)

        viewModel.dismissProgressDialog(1)

        awaitShownId(null)
    }

    @Test
    fun `띄운 작업이 끝나면 다이얼로그를 띄우지 않는다`() = runTest {
        backgroundScope.launch { viewModel.shownProgress.collect {} }
        progressRepo.setProgressState(1, uploadAt(30))
        awaitShownId(1)

        progressRepo.setProgressState(1, uploadAt(100))

        awaitShownId(null)
    }

    @Test
    fun `알림 클릭으로 그 작업의 다이얼로그를 띄우고 연결된 원격 세션이 있는 원격 작업이면 이동을 요청한다`() = runTest {
        backgroundScope.launch { viewModel.shownProgress.collect {} }
        progressRepo.setProgressState(1, uploadAt(30))
        progressRepo.setProgressState(2, copyAt(10))
        awaitShownId(2)
        viewModel.dismissProgressDialog(2)
        awaitShownId(null)

        viewModel.requestShowProgressDialog(FileOperationType.UPLOAD.intentId, instanceId = 1)

        awaitShownId(1)
        assertEquals(Unit, viewModel.remoteProgressNavigation.value)
    }

    @Test
    fun `연결된 원격 세션이 없으면 원격 작업 알림 클릭은 다이얼로그만 띄우고 이동을 요청하지 않는다`() = runTest {
        backgroundScope.launch { viewModel.shownProgress.collect {} }
        progressRepo.setProgressState(1, uploadAt(30))
        awaitShownId(1)
        viewModel.dismissProgressDialog(1)
        awaitShownId(null)
        connection.connectionState.value = RemoteConnectionState.Lost

        viewModel.requestShowProgressDialog(FileOperationType.UPLOAD.intentId, instanceId = 1)

        awaitShownId(1)
        assertNull(viewModel.remoteProgressNavigation.value)
    }

    @Test
    fun `원격 삭제 알림 클릭은 원격 화면 이동을 요청한다`() = runTest {
        viewModel.requestShowProgressDialog(FileOperationType.REMOTE_DELETE.intentId, instanceId = 1)

        assertEquals(Unit, viewModel.remoteProgressNavigation.value)
    }

    @Test
    fun `로컬 삭제 알림 클릭은 화면 이동을 요청하지 않는다`() = runTest {
        viewModel.requestShowProgressDialog(FileOperationType.DELETE.intentId, instanceId = 1)

        assertNull(viewModel.remoteProgressNavigation.value)
    }

    @Test
    fun `로컬 작업 알림 클릭은 화면 이동을 요청하지 않는다`() = runTest {
        viewModel.requestShowProgressDialog(FileOperationType.COPY.intentId, instanceId = 1)

        assertNull(viewModel.remoteProgressNavigation.value)
    }

    @Test
    fun `끝난 작업은 띄우지 않는다`() = runTest {
        backgroundScope.launch { viewModel.shownProgress.collect {} }
        progressRepo.setProgressState(1, uploadAt(50))
        progressRepo.setProgressState(2, uploadAt(100))

        awaitShownId(1)
    }

    @Test
    fun `크기를 모르는 파일이 섞인 작업은 퍼센트가 없어도 진행 중으로 띄운다`() = runTest {
        backgroundScope.launch { viewModel.shownProgress.collect {} }
        progressRepo.setProgressState(1, uploadAt(50))
        val partlyUnknown = ProgressPhase.Bytes(ByteAmount.PartlyUnknown(KnownSizeProgress(100, 100, 100, 1, 10)), 110, 0, 2, 2, null)
        progressRepo.setProgressState(2, ProgressState(FileOperationType.DOWNLOAD, partlyUnknown))

        awaitShownId(2)
    }

    @Test
    fun `아직 셀 것이 없는 시작 상태의 작업도 진행 중으로 띄운다`() = runTest {
        backgroundScope.launch { viewModel.shownProgress.collect {} }
        progressRepo.setProgressState(1, uploadAt(50))
        progressRepo.setProgressState(2, ProgressState(FileOperationType.DELETE, ProgressPhase.Starting))

        awaitShownId(2)
    }

    @Test
    fun `앱을 열 때 이미 진행 중인 작업은 띄우지 않고 그 뒤 시작한 작업은 띄운다`() = runTest {
        progressRepo.setProgressState(1, uploadAt(30))
        viewModel = createViewModel()
        backgroundScope.launch { viewModel.shownProgress.collect {} }
        val shownBeforeNewJob = withContext(Dispatchers.Default) {
            withTimeoutOrNull(1_000) { viewModel.shownProgress.first { it != null } }
        }
        assertNull(shownBeforeNewJob)

        progressRepo.setProgressState(2, copyAt(0))

        awaitShownId(2)
    }

    @Test
    fun `알림 클릭으로 앱을 열면 이미 진행 중이던 그 작업을 띄운다`() = runTest {
        progressRepo.progressMap.value = mapOf(1 to uploadAt(30), 2 to copyAt(10))
        viewModel = createViewModel()
        backgroundScope.launch { viewModel.shownProgress.collect {} }

        viewModel.requestShowProgressDialog(FileOperationType.UPLOAD.intentId, instanceId = 1)

        awaitShownId(1)
    }

    private fun createViewModel() = ProgressDialogViewModel(
        progressUseCase = ProgressUseCase(progressRepo),
        cancelOperationUseCase = idleCancelOperationUseCase(),
        remoteSessionCheckUseCase = RemoteSessionCheckUseCase(connection, RecordingOperationNotices()),
        defaultDispatcher = dispatcher
    )

    private suspend fun awaitShownId(expected: Int?) {
        viewModel.shownProgress.first { it?.instanceId == expected }
    }

    private fun uploadAt(progress: Int) = ProgressState(FileOperationType.UPLOAD, bytesAt(progress))

    private fun copyAt(progress: Int) = ProgressState(FileOperationType.COPY, bytesAt(progress))

    private fun bytesAt(progress: Int) = ProgressPhase.Bytes(ByteAmount.Known(progress, 100), progress.toLong(), 0, 1, 1, null)
}

internal class MutableProgressRepository : ProgressRepository {
    override val progressMap = MutableStateFlow<Map<Int, ProgressState>>(emptyMap())
    fun setProgressState(instanceId: Int, state: ProgressState) {
        progressMap.value = progressMap.value + (instanceId to state)
    }
    fun removeProgress(instanceId: Int) {
        progressMap.value = progressMap.value - instanceId
    }
}

