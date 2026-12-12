package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** 진행 표시 작업은 작업마다 세션을 따로 연다 — 탐색 세션의 접속·종료가 진행 중인 작업을 기다리거나 끊지 않도록(#436). 세션은 접속 한 번만 살므로([FtpSession]) 접속할 때마다 새 탐색 세션을 만든다. 잠금 규칙: 탐색 세션·연결 상태·작업 중 표시의 갱신은 stateMutex로 직렬화하고, 이 잠금을 쥔 채 세션의 잠금을 기다리지 않는다(세션은 끊김을 알릴 때 자기 잠금을 놓은 뒤 이 잠금을 얻는다). */
@Singleton
internal class FtpSessionManager(
    private val lossNotices: ConnectionLossNoticeReporter,
    private val scope: CoroutineScope,
    private val newClient: () -> SessionFtpClient,
    private val ioTimeoutMillis: Int = FtpSession.IO_TIMEOUT_MILLIS,
    private val keepAliveIntervalMillis: Long = KEEPALIVE_INTERVAL_MS
) {

    @Inject constructor(lossNotices: ConnectionLossNoticeReporter, @ApplicationScope scope: CoroutineScope) :
        this(lossNotices, scope, ::SessionFtpClient)

    private class Browsing(val token: RemoteSession, val session: FtpSession) {
        val parts = FtpBrowsingParts(session)
        /** stateMutex 안에서만 쓴다. 읽는 쪽(close)은 탐색 세션에서 뺀 뒤에만 읽으므로 같은 잠금이 쓰기를 보이게 한다. */
        var keepAlive: Job? = null

        suspend fun close() {
            keepAlive?.cancel()
            session.close()
        }
    }

    /** 접속을 접속끼리만 차례로 하게 한다. 종료·끊김 종료는 이 잠금을 기다리지 않는다 — 진행 중인 접속도 끝낼 수 있어야 한다. */
    private val connectMutex = Mutex()
    private val stateMutex = Mutex()
    /** stateMutex 안에서만 바꾼다. 명령을 보내는 쪽은 잠금 없이 읽는다. */
    @Volatile private var browsing: Browsing? = null
    /** stateMutex 안에서만 바꾸고 잠금 없이 읽는다. */
    @Volatile private var connected: RemoteSession? = null
    /** stateMutex 안에서만 읽고 쓴다. */
    private var busyCount = 0
    private val lastSessionId = AtomicLong()

    private val _connectionState = MutableStateFlow<RemoteConnectionState>(RemoteConnectionState.Disconnected)
    /**
     * 탐색 세션의 연결 상태. 예기치 않은 끊김과 앱이 요청한 종료를 구분해, 끊김은 다음 연결 시도([connect])나 종료 요청까지 [RemoteConnectionState.Lost]로 남긴다.
     */
    val connectionState: StateFlow<RemoteConnectionState> = _connectionState.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    fun current(): RemoteSession? = connected

    /** (본문, `lossNotices.connectionStarted()` 옆) 새 연결이 끊긴 것으로 보이지 않도록 아직 알리지 않은 이전 끊김을 뺀다. */
    suspend fun connect(server: RemoteStorageItem): ConnectResult = connectMutex.withLock {
        val token = RemoteSession(lastSessionId.incrementAndGet(), server)
        val mine = Browsing(token, newSession(onLost = { markBrowsingLost(token) }))
        val previous = stateMutex.withLock {
            beginBusyLocked()
            lossNotices.connectionStarted()
            replaceBrowsingLocked(mine, RemoteConnectionState.Disconnected)
        }
        var result: ConnectResult? = null
        try {
            previous?.let { scope.launch { it.close() } }
            settle(mine, mine.session.open(endpointOf(server))).also { result = it }
        } finally {
            withContext(NonCancellable) {
                // 지금 연결돼 있는지가 아니라 연결에 성공했는지로 판정한다 — 성공 직후 끊긴 세션(Lost)을 실패로 보고 치우면 종료 요청이 Lost를 지우지 못한다
                val abandoned = stateMutex.withLock {
                    endBusyLocked()
                    (browsing === mine && result != ConnectResult.Connected).also { if (it) browsing = null }
                }
                // 실패했거나 취소된 접속의 세션은 탐색 세션으로 남기지 않고 닫는다 — 열린 뒤에 취소됐으면 로그인된 연결이 남지 않도록
                if (abandoned) mine.session.close()
            }
        }
    }

    private suspend fun settle(mine: Browsing, opening: SessionOpening): ConnectResult {
        val isConnected = stateMutex.withLock {
            val stillMine = opening == SessionOpening.Opened && browsing === mine
            if (stillMine) {
                connected = mine.token
                _connectionState.value = RemoteConnectionState.Connected(mine.token.server.name)
                mine.keepAlive = scope.launch { mine.session.keepAlive(keepAliveIntervalMillis) }
            }
            stillMine
        }
        if (isConnected) return ConnectResult.Connected
        if (opening == SessionOpening.Opened) mine.session.close()
        return ConnectResult.Failed(connectFailureReasonOf(opening))
    }

    /**
     * 열렸지만 연결로 보지 않은 세션(연 사이 종료나 다른 접속으로 바뀜)은 다시 시도하면 될 수 있는 실패다.
     */
    private fun connectFailureReasonOf(opening: SessionOpening): ConnectFailureReason = when (opening) {
        SessionOpening.ListingFormatUnknown -> ConnectFailureReason.LISTING_FORMAT_UNKNOWN
        is SessionOpening.BinaryTypeRefused -> ConnectFailureReason.BINARY_TYPE_REFUSED
        is SessionOpening.LoginRefused -> ConnectFailureReason.LOGIN_REFUSED
        is SessionOpening.IoFailed -> unreachableReasonOf(opening.cause)
        SessionOpening.Opened, is SessionOpening.ServiceUnavailable, SessionOpening.ClosedWhileOpening -> ConnectFailureReason.CONNECTION_FAILED
    }

    /**
     * 접속·응답 읽기에서 난 예외를 연결 실패 이유로 바꾼다. 예외와 그 원인을 차례로 보고 처음 알아본 것으로 정한다 —
     * commons-net은 접속 인사를 기다리다 난 시간 초과를 원인으로 담은 IOException으로 감싸 던진다.
     */
    private fun unreachableReasonOf(cause: IOException): ConnectFailureReason =
        generateSequence<Throwable>(cause) { it.cause }.firstNotNullOfOrNull(::knownConnectFailureOf) ?: ConnectFailureReason.CONNECTION_FAILED

    /** Android는 소켓 연결 실패를 errno와 관계없이 대부분 [ConnectException]으로 던지므로, 서버의 거부와 네트워크 문제를 나누지 않고 접속할 수 없음으로 본다. */
    private fun knownConnectFailureOf(error: Throwable): ConnectFailureReason? = when (error) {
        is SocketTimeoutException -> ConnectFailureReason.TIMED_OUT
        is UnknownHostException -> ConnectFailureReason.HOST_NOT_FOUND
        is ConnectException, is NoRouteToHostException -> ConnectFailureReason.UNREACHABLE
        else -> null
    }

    /** 연결 작업 중에 불려도 그 작업이 연결 성공으로 끝나지 않게 한다 — 앱 종료 뒤에 연결이 남지 않도록. */
    suspend fun disconnect() {
        val previous = stateMutex.withLock {
            val current = browsing ?: return
            beginBusyLocked()
            replaceBrowsingLocked(null, RemoteConnectionState.Disconnected)
            current
        }
        closeAndEndBusy(previous)
    }

    /** 앱이 연결을 더 유지할 수 없을 때 쓴다 — 사용자가 요청한 종료가 아니므로 끊김으로 남긴다. 연결돼 있는지를 종료 기록과 같은 잠금 안에서 확인한다 — 연결 작업 중인 세션(보호하던 연결이 아닌 새 연결)을 끝내거나, 이미 끊긴 세션의 끊김을 종료로 덮어쓰지 않도록. */
    suspend fun drop(): Boolean {
        val dropped = stateMutex.withLock {
            if (connected == null) return false
            beginBusyLocked()
            lossNotices.connectedSessionLost()
            replaceBrowsingLocked(null, RemoteConnectionState.Lost)
        }
        closeAndEndBusy(dropped)
        return true
    }

    /**
     * 탐색 세션의 명령 부품으로 [block]을 실행한다. 목록 조회가 쓴다 — 이전 목록 요청의 결과는 목록 요청 세대가 버리므로 세션 표지를 확인하지 않는다.
     * @param block 탐색 세션의 부품으로 실행할 명령
     * @return block의 결과. 탐색 세션이 없으면 [FailureReason.NotConnected]
     */
    suspend fun <T> withBrowsingSession(block: suspend (FtpBrowsingParts<FtpSession>) -> IoResult<T>): IoResult<T> {
        val current = browsing ?: return IoResult.ConnectionLost(FailureReason.NotConnected)
        return block(current.parts)
    }

    /**
     * [token]의 세션이 지금의 탐색 세션일 때만 그 명령 부품으로 [block]을 실행한다. 진행 표시가 없는 원격 작업(이름 변경·새 폴더)이 쓴다.
     * 그 사이 다른 서버에 접속했거나 종료됐으면 실행하지 않는다 — 고른 세션이 아닌 곳에 명령을 보내지 않도록.
     * @param token 작업을 요청할 때 묶은 세션 표지
     * @param block 탐색 세션의 부품으로 실행할 명령
     * @return block의 결과. 탐색 세션이 [token]의 세션이 아니면 [FailureReason.NotConnected]
     */
    suspend fun <T> withBrowsingSession(token: RemoteSession, block: suspend (FtpBrowsingParts<FtpSession>) -> IoResult<T>): IoResult<T> {
        val current = browsing?.takeIf { it.token.id == token.id } ?: return IoResult.ConnectionLost(FailureReason.NotConnected)
        return block(current.parts)
    }

    /** 지원: 탐색 세션 하나와 진행 중인 작업 수만큼의 동시 접속을 허용하는 서버. */
    suspend fun <T> withOperationSession(token: RemoteSession, block: suspend (FtpOperationParts<FtpSession>) -> IoResult<T>): IoResult<T> {
        val session = newSession()
        try {
            return when (val opening = session.open(endpointOf(token.server))) {
                SessionOpening.Opened -> runKeepingAlive(session, block)
                is SessionOpening.ServerRefusal -> openFailure(FailureReason.ServerRefused(RemoteStep.OPEN_SESSION, opening.reply))
                SessionOpening.ListingFormatUnknown -> openFailure(FailureReason.RemoteStepFailed(RemoteStep.OPEN_SESSION, FailureReason.ListingFormatUnknown))
                is SessionOpening.IoFailed -> openFailure(FailureReason.RemoteStepFailed(RemoteStep.OPEN_SESSION, connectionFailureReason(opening.cause)))
                SessionOpening.ClosedWhileOpening -> openFailure(FailureReason.RemoteStepFailed(RemoteStep.OPEN_SESSION, FailureReason.ConnectionClosed))
            }
        } finally {
            withContext(NonCancellable) { session.close() }
        }
    }

    private suspend fun <T> runKeepingAlive(session: FtpSession, block: suspend (FtpOperationParts<FtpSession>) -> IoResult<T>): IoResult<T> = coroutineScope {
        val keepAlive = launch { session.keepAlive(keepAliveIntervalMillis) }
        try {
            block(FtpOperationParts(session))
        } finally {
            keepAlive.cancel()
        }
    }

    private fun openFailure(reason: FailureReason): IoResult<Nothing> = IoResult.ConnectionLost(reason)

    /**
     * 연결 상태를 끊김으로 바꾸는 것과 같은 잠금 안에서 알림함에 넣는다 — 상태와 알림이 어긋나지 않도록.
     */
    private suspend fun markBrowsingLost(token: RemoteSession) = stateMutex.withLock {
        if (connected !== token) return@withLock
        connected = null
        _connectionState.value = RemoteConnectionState.Lost
        lossNotices.connectedSessionLost()
    }

    private fun replaceBrowsingLocked(next: Browsing?, state: RemoteConnectionState): Browsing? {
        val previous = browsing
        browsing = next
        connected = null
        _connectionState.value = state
        return previous
    }

    private suspend fun closeAndEndBusy(target: Browsing?) {
        try {
            target?.close()
        } finally {
            withContext(NonCancellable) { stateMutex.withLock { endBusyLocked() } }
        }
    }

    private fun beginBusyLocked() {
        busyCount++
        _isConnecting.value = true
    }

    private fun endBusyLocked() {
        busyCount--
        _isConnecting.value = busyCount > 0
    }

    private fun newSession(onLost: suspend () -> Unit = {}): FtpSession = FtpSession(newClient(), ioTimeoutMillis, onLost)

    private fun endpointOf(server: RemoteStorageItem): FtpEndpoint = when (val settings = server.settings) {
        is RemoteProtocolSettings.Ftp -> FtpEndpoint(server.address, server.port, server.userId, server.password, settings.encoding)
    }
}
