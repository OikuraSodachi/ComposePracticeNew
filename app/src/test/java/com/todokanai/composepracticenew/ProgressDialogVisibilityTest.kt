package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.KnownSizeProgress
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.RemoteConnectionState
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

/**
 * [ProgressDialogViewModel]이 진행 중인 작업 목록·닫기·알림 클릭을 받아 진행률 다이얼로그에 띄울 작업 하나를 내보내는지 검증하는 단위 테스트.
 * 어느 작업을 띄울지의 세부 규칙은 ProgressDialogSelectionTest가 검증한다.
 * 띄울 작업 계산은 주입한 테스트 디스패처에서 바로 끝나며, 기대하는 값이 나왔는지는 그 값을 고를 때까지 기다려 확인한다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProgressDialogVisibilityTest {

    /** 테스트가 작업의 진행 상태를 직접 넣는 진행 저장소. */
    private val progressRepo = MutableProgressRepository()
    /** 연결 상태를 테스트가 바꾸는 연결 저장소. 연결된 상태로 시작한다. */
    private val connection = FakeConnectionRepository()

    /** 검증 대상 ViewModel. 테스트마다 새로 만든다. */
    private lateinit var viewModel: ProgressDialogViewModel

    /** 메인과 ViewModel에 주입하는 포맷 디스패처를 함께 맡는 테스트 디스패처. */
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

        viewModel.requestShowProgressDialog(FileOperationType.UPLOAD.id, instanceId = 1)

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

        viewModel.requestShowProgressDialog(FileOperationType.UPLOAD.id, instanceId = 1)

        awaitShownId(1)
        assertNull(viewModel.remoteProgressNavigation.value)
    }

    @Test
    fun `원격 삭제 알림 클릭은 원격 화면 이동을 요청한다`() = runTest {
        viewModel.requestShowProgressDialog(FileOperationType.REMOTE_DELETE.id, instanceId = 1)

        assertEquals(Unit, viewModel.remoteProgressNavigation.value)
    }

    @Test
    fun `로컬 삭제 알림 클릭은 화면 이동을 요청하지 않는다`() = runTest {
        viewModel.requestShowProgressDialog(FileOperationType.DELETE.id, instanceId = 1)

        assertNull(viewModel.remoteProgressNavigation.value)
    }

    @Test
    fun `로컬 작업 알림 클릭은 화면 이동을 요청하지 않는다`() = runTest {
        viewModel.requestShowProgressDialog(FileOperationType.COPY.id, instanceId = 1)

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
        val partlyUnknown = ProgressPhase.Bytes(ByteAmount.PartlyUnknown(KnownSizeProgress(100, 100, 100, 1, 10)), 110, 2, 2, null)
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
        // 띄울 작업은 ViewModel을 만들 때 이미 진행 중인 작업을 아는 상태로 정해지고, 계산은 주입한 테스트 디스패처에서 구독하는 즉시 끝난다 — 1초 동안 아무것도 띄우지 않는지 본다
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

        viewModel.requestShowProgressDialog(FileOperationType.UPLOAD.id, instanceId = 1)

        awaitShownId(1)
    }

    /** [progressRepo]의 지금 상태로 ViewModel을 만든다. 앱을 여는 시점에 해당한다. */
    private fun createViewModel() = ProgressDialogViewModel(
        progressUseCase = ProgressUseCase(progressRepo),
        cancelOperationUseCase = idleCancelOperationUseCase(),
        remoteSessionCheckUseCase = RemoteSessionCheckUseCase(connection, RecordingOperationNotices()),
        defaultDispatcher = dispatcher
    )

    /** 띄울 작업의 ID가 [expected]가 될 때까지 기다린다. 끝내 되지 않으면 runTest 시간 제한으로 실패한다. */
    private suspend fun awaitShownId(expected: Int?) {
        viewModel.shownProgress.first { it?.instanceId == expected }
    }

    // 업로드·복사가 실제로 보고하는 바이트 단계로 만든다 — 표시 판정의 Bytes 갈래를 테스트가 지나도록
    private fun uploadAt(progress: Int) = ProgressState(FileOperationType.UPLOAD, bytesAt(progress))

    private fun copyAt(progress: Int) = ProgressState(FileOperationType.COPY, bytesAt(progress))

    private fun bytesAt(progress: Int) = ProgressPhase.Bytes(ByteAmount.Known(progress, 100), progress.toLong(), 1, 1, null)
}

/** 진행 상태를 테스트가 직접 넣고 빼는 테스트용 진행 저장소. */
internal class MutableProgressRepository : ProgressRepository {
    override val progressMap = MutableStateFlow<Map<Int, ProgressState>>(emptyMap())
    fun setProgressState(instanceId: Int, state: ProgressState) {
        progressMap.value = progressMap.value + (instanceId to state)
    }
    fun removeProgress(instanceId: Int) {
        progressMap.value = progressMap.value - instanceId
    }
}

