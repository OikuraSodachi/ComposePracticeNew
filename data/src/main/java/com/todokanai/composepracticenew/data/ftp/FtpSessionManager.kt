package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.notice.ConnectionLossNoticeReporter
import com.todokanai.composepracticenew.datasource.cancelledIfStoppedMidway
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.operation.keepingFinished
import kotlinx.coroutines.CoroutineDispatcher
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
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class FtpSessionManager(
    private val lossNotices: ConnectionLossNoticeReporter,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val newClient: () -> SessionFtpClient,
    private val ioTimeoutMillis: Int = FtpSession.IO_TIMEOUT_MILLIS,
    private val keepAliveIntervalMillis: Long = KEEPALIVE_INTERVAL_MS,
    private val enableKeepAlive: (Socket) -> Unit = ::enableControlKeepAlive
) {

    @Inject constructor(
        lossNotices: ConnectionLossNoticeReporter,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(lossNotices, scope, ioDispatcher, ::SessionFtpClient)

    private class Browsing(val token: RemoteSession, val session: FtpSession, ioDispatcher: CoroutineDispatcher) {
        val parts = FtpBrowsingParts(session, ioDispatcher)
        var keepAlive: Job? = null

        suspend fun close() {
            keepAlive?.cancel()
            session.close()
        }
    }

    private val connectMutex = Mutex()
    private val stateMutex = Mutex()
    @Volatile private var browsing: Browsing? = null
    @Volatile private var connected: RemoteSession? = null
    private var busyCount = 0
    private val lastSessionId = AtomicLong()

    private val _connectionState = MutableStateFlow<RemoteConnectionState>(RemoteConnectionState.Disconnected)
    val connectionState: StateFlow<RemoteConnectionState> = _connectionState.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    fun current(): RemoteSession? = connected

    fun currentEncoding(): String? = connected?.let { endpointOf(it.server).controlEncoding }

    suspend fun connect(server: RemoteStorageItem): ConnectResult = connectMutex.withLock {
        val token = RemoteSession(lastSessionId.incrementAndGet(), server)
        val mine = Browsing(token, newSession(onLost = { markBrowsingLost(token) }), ioDispatcher)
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
                val abandoned = stateMutex.withLock {
                    endBusyLocked()
                    (browsing === mine && result != ConnectResult.Connected).also { if (it) browsing = null }
                }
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

    private fun connectFailureReasonOf(opening: SessionOpening): ConnectFailureReason = when (opening) {
        SessionOpening.ListingFormatUnknown -> ConnectFailureReason.ListingFormatUnknown
        is SessionOpening.BinaryTypeRefused -> ConnectFailureReason.BinaryTypeRefused(opening.reply)
        is SessionOpening.LoginRefused -> ConnectFailureReason.LoginRefused(opening.reply)
        is SessionOpening.ServiceUnavailable -> ConnectFailureReason.ServiceUnavailable(opening.reply)
        is SessionOpening.CredentialsUnencodable -> ConnectFailureReason.CredentialsUnencodable
        is SessionOpening.IoFailed -> unreachableReasonOf(opening.cause)
        SessionOpening.Opened, SessionOpening.ClosedWhileOpening -> ConnectFailureReason.ConnectionFailed
    }

    private fun unreachableReasonOf(cause: IOException): ConnectFailureReason =
        generateSequence<Throwable>(cause) { it.cause }.firstNotNullOfOrNull(::knownConnectFailureOf) ?: ConnectFailureReason.ConnectionFailed

    private fun knownConnectFailureOf(error: Throwable): ConnectFailureReason? = when (error) {
        is SocketTimeoutException -> ConnectFailureReason.TimedOut
        is UnknownHostException -> ConnectFailureReason.HostNotFound
        is ConnectException, is NoRouteToHostException -> ConnectFailureReason.Unreachable
        else -> null
    }

    suspend fun disconnect() {
        val previous = stateMutex.withLock {
            val current = browsing ?: return
            beginBusyLocked()
            replaceBrowsingLocked(null, RemoteConnectionState.Disconnected)
            current
        }
        closeAndEndBusy(previous)
    }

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

    suspend fun <T> withBrowsingSession(block: suspend (FtpBrowsingParts<FtpSession>) -> IoResult<T>): IoResult<T> {
        val current = browsing ?: return IoResult.ConnectionLost(FailureReason.NotConnected)
        return block(current.parts)
    }

    suspend fun <T> withBrowsingSession(token: RemoteSession, block: suspend (FtpBrowsingParts<FtpSession>) -> IoResult<T>): IoResult<T> {
        val current = browsing?.takeIf { it.token.id == token.id } ?: return IoResult.ConnectionLost(FailureReason.NotConnected)
        return block(current.parts)
    }

    suspend fun <T> withOperationSession(token: RemoteSession, block: suspend (FtpOperationParts<FtpSession>) -> IoResult<T>): IoResult<T> =
        runInOwnSession(token, block).cancelledIfStoppedMidway()

    private suspend fun <T> runInOwnSession(token: RemoteSession, block: suspend (FtpOperationParts<FtpSession>) -> IoResult<T>): IoResult<T> {
        val session = newSession()
        try {
            return when (val opening = session.open(endpointOf(token.server))) {
                SessionOpening.Opened -> runKeepingAlive(session, block)
                is SessionOpening.ServerRefusal -> openFailure(FailureReason.ServerRefused(RemoteStep.OPEN_SESSION, opening.reply))
                SessionOpening.ListingFormatUnknown -> openFailure(FailureReason.RemoteStepFailed(RemoteStep.OPEN_SESSION, FailureReason.ListingFormatUnknown))
                is SessionOpening.CredentialsUnencodable -> openFailure(FailureReason.RemoteStepFailed(RemoteStep.OPEN_SESSION, FailureReason.UnencodableText(opening.encoding)))
                is SessionOpening.IoFailed -> openFailure(FailureReason.RemoteStepFailed(RemoteStep.OPEN_SESSION, connectionFailureReason(opening.cause)))
                SessionOpening.ClosedWhileOpening -> openFailure(FailureReason.RemoteStepFailed(RemoteStep.OPEN_SESSION, FailureReason.ConnectionClosed))
            }
        } finally {
            withContext(NonCancellable) { session.close() }
        }
    }

    private suspend fun <T> runKeepingAlive(session: FtpSession, block: suspend (FtpOperationParts<FtpSession>) -> IoResult<T>): IoResult<T> = keepingFinished { finish ->
        coroutineScope {
            val keepAlive = launch { session.keepAlive(keepAliveIntervalMillis) }
            try {
                finish(block(FtpOperationParts(session, ioDispatcher)))
            } finally {
                keepAlive.cancel()
            }
        }
    }

    private fun openFailure(reason: FailureReason): IoResult<Nothing> = IoResult.ConnectionLost(reason)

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

    private fun newSession(onLost: suspend () -> Unit = {}): FtpSession = FtpSession(newClient(), ioDispatcher, ioTimeoutMillis, enableKeepAlive, onLost)

    private fun endpointOf(server: RemoteStorageItem): FtpEndpoint = when (val settings = server.settings) {
        is RemoteProtocolSettings.Ftp -> FtpEndpoint(server.address, server.port, server.userId, server.password, settings.encoding)
    }
}
