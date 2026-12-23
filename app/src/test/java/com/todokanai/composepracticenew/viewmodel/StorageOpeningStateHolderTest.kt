package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.FakeConnectionRepository
import com.todokanai.composepracticenew.FakeNavigator
import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.RemoteStorageItem as DomainRemoteStorageItem
import com.todokanai.composepracticenew.repository.ConnectAttemptListener
import com.todokanai.composepracticenew.repository.ConnectFailureAlertReporter
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.RemoteConnectionController
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import com.todokanai.composepracticenew.repository.RemoteRootNavigator
import com.todokanai.composepracticenew.ui.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem
import com.todokanai.composepracticenew.ui.model.StorageExit
import com.todokanai.composepracticenew.usecase.ConnectFailureReportUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StorageOpeningStateHolderTest {

    private val navigator = GatedNavigator()
    private val connection = GatedConnection()

    @Test
    fun `로컬 저장소를 열면 로컬 목록으로 넘어가라고 요청한다`() {
        val opening = opening()

        opening.openLocalStorage("/a")
        navigator.finish(NavigateResult.Navigated)

        assertEquals(StorageExit.LOCAL_LIST, opening.exitRequest.value)
    }

    @Test
    fun `열기가 끝나기 전에 화면을 떠나면 끝난 뒤 요청하지 않는다`() {
        val opening = opening()

        opening.openLocalStorage("/a")
        opening.onScreenLeft()
        navigator.finish(NavigateResult.Navigated)

        assertNull(opening.exitRequest.value)
    }

    @Test
    fun `연결 중에 화면을 떠나면 연결에 성공해도 원격 목록으로 넘어가라고 요청하지 않는다`() {
        val opening = opening()

        opening.openRemoteStorage(remoteItem())
        opening.onScreenLeft()
        connection.finish(ConnectResult.Connected)

        assertNull(opening.exitRequest.value)
    }

    @Test
    fun `화면을 떠나면 처리하지 않은 요청을 버린다`() {
        val opening = opening()
        opening.openLocalStorage("/a")
        navigator.finish(NavigateResult.Navigated)

        opening.onScreenLeft()

        assertNull(opening.exitRequest.value)
    }

    @Test
    fun `떠난 뒤 다시 연 저장소는 이동을 요청한다`() {
        val opening = opening()
        opening.openLocalStorage("/a")
        opening.onScreenLeft()
        navigator.finish(NavigateResult.Navigated)

        opening.openLocalStorage("/b")
        navigator.finish(NavigateResult.Navigated)

        assertEquals(StorageExit.LOCAL_LIST, opening.exitRequest.value)
    }

    @Test
    fun `열기가 진행 중이면 다른 저장소 열기를 무시한다`() {
        val opening = opening()

        opening.openLocalStorage("/a")
        opening.openRemoteStorage(remoteItem())

        assertEquals(listOf("/a"), navigator.requested)
        assertEquals(0, connection.attempts)
    }

    private fun opening() = StorageOpeningStateHolder(
        scope = CoroutineScope(UnconfinedTestDispatcher()),
        remoteConnectionUseCase = RemoteConnectionUseCase(connection, NoOpRootNavigator, NoOpAttemptListener),
        connectionStateUseCase = RemoteConnectionStateUseCase(connection),
        localNavigator = navigator.let { FileNavigatorUseCase(it, it.paths) },
        connectFailureReportUseCase = ConnectFailureReportUseCase(NoOpFailureAlerts),
    )

    private fun remoteItem() = RemoteStorageItem(
        id = 1, name = "server", address = "host", port = 21, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("UTF-8")
    )

    private class GatedNavigator(val paths: FakeNavigator = FakeNavigator()) : FileNavigatorRepository by paths {
        val requested = mutableListOf<String>()
        private var result = CompletableDeferred<NavigateResult>()

        override suspend fun navigate(path: String): NavigateResult {
            requested += path
            return result.await()
        }

        fun finish(outcome: NavigateResult) {
            result.complete(outcome)
            result = CompletableDeferred()
        }
    }

    private class GatedConnection(private val base: FakeConnectionRepository = FakeConnectionRepository()) :
        RemoteConnectionRepository by base, RemoteConnectionController by base {
        var attempts = 0
        private val result = CompletableDeferred<ConnectResult>()

        override suspend fun connect(item: DomainRemoteStorageItem): ConnectResult {
            attempts++
            return result.await()
        }

        fun finish(outcome: ConnectResult) {
            result.complete(outcome)
        }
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
