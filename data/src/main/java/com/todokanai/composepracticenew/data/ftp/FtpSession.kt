package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPConnectionClosedException
import org.apache.commons.net.ftp.FTPReply
import java.io.Closeable
import java.io.IOException
import java.net.Socket
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean

internal class FtpSession(
    private val client: SessionFtpClient,
    private val ioDispatcher: CoroutineDispatcher,
    ioTimeoutMillis: Int = IO_TIMEOUT_MILLIS,
    private val enableKeepAlive: (Socket) -> Unit = ::enableControlKeepAlive,
    private val onLost: suspend () -> Unit = {}
) : FtpCommandSession, FtpDataCommandSession {

    init {
        require(ioTimeoutMillis > 0) { "ioTimeoutMillis must be positive: $ioTimeoutMillis" }
    }

    private val stateMutex = Mutex()
    private val ioMutex = Mutex()
    private var isLoggedIn = false
    private var isClosed = false
    private val openRequested = AtomicBoolean(false)
    private val sockets = AbortableSocketFactory(writeTimeoutMillis = ioTimeoutMillis.toLong()).also { client.setSocketFactory(it) }

    init {
        client.defaultTimeout = ioTimeoutMillis
        client.setDataTimeout(Duration.ofMillis(ioTimeoutMillis.toLong()))
        client.setServerSocketFactory(PassiveOnlyServerSocketFactory())
    }

    override suspend fun isReady(): Boolean = stateMutex.withLock { client.isConnected && isLoggedIn }

    suspend fun <T> withClient(block: suspend (SessionFtpClient) -> T): T = ioMutex.withLock { block(client) }

    override suspend fun <T> withConnectedClient(block: suspend (FtpCommandClient) -> IoResult.SingleResult<T>): IoResult.SingleResult<T> = withClient { client ->
        if (!isReady()) return@withClient IoResult.ConnectionLost(FailureReason.NotConnected)
        try {
            block(client)
        } catch (e: UnencodableCommandException) {
            IoResult.ItemFailed(FailureReason.UnencodableText(e.encoding))
        } catch (e: IOException) {
            endUnusableSession()
            IoResult.ConnectionLost(connectionFailureReason(e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            endUnusableSession()
            throw e
        }
    }

    suspend fun sendNoOp(): IoResult<Unit> = withConnectedClient { client ->
        withContext(ioDispatcher) { client.sendNoOp() }
        IoResult.Done
    }

    override fun <S : Closeable> openDataConnection(open: () -> S?): DataConnectionOpening<S> {
        val opened = mutableListOf<WriteBoundedSocket>()
        val stream = try {
            sockets.capturing(opened, open)
        } catch (e: IOException) {
            if (!isDataSocketUnconnected(opened)) throw e
            opened.forEach { runCatching { it.close() } }
            return DataConnectionOpening.NotConnected(e)
        }
        return if (stream == null) DataConnectionOpening.Refused else DataConnectionOpening.Opened(DataConnection(stream, opened))
    }

    private fun isDataSocketUnconnected(opened: List<WriteBoundedSocket>): Boolean =
        opened.isNotEmpty() && opened.none { it.isConnected }

    override suspend fun endUnusableSession() {
        withContext(NonCancellable) {
            withContext(ioDispatcher) {
                markConnectionDropped()
                runCatching { client.disconnect() }
            }
        }
    }

    suspend fun open(endpoint: FtpEndpoint): SessionOpening {
        check(openRequested.compareAndSet(false, true)) { "FtpSession can be opened only once" }
        return coroutineScope {
            val opening = async(ioDispatcher) { withClient { client -> openOn(client, endpoint) } }
            try {
                opening.await()
            } catch (e: CancellationException) {
                withContext(NonCancellable) { close() }
                throw e
            }
        }
    }

    private suspend fun openOn(client: SessionFtpClient, endpoint: FtpEndpoint): SessionOpening {
        val result = try {
            client.connectTimeout = CONNECT_TIMEOUT_MS
            client.setControlEncoding(endpoint.controlEncoding)
            connectKeepingAlive(client, endpoint)
            val checked = loginAndCheck(client, endpoint)
            if (checked != SessionOpening.Opened) checked
            else if (markLoggedIn(client.printWorkingDirectory())) SessionOpening.Opened
            else SessionOpening.ClosedWhileOpening
        } catch (e: IOException) {
            failedOpening(client, e)
        }
        if (result != SessionOpening.Opened) closeQuietly(client)
        return result
    }

    private fun connectKeepingAlive(client: SessionFtpClient, endpoint: FtpEndpoint) {
        val control = mutableListOf<WriteBoundedSocket>()
        sockets.capturing(control) { client.connect(ftpServerOf(endpoint.address), endpoint.port) }
        control.forEach(enableKeepAlive)
    }

    private fun loginAndCheck(client: SessionFtpClient, endpoint: FtpEndpoint): SessionOpening {
        val loggedIn = try {
            client.login(endpoint.userId, endpoint.password)
        } catch (e: UnencodableCommandException) {
            return SessionOpening.CredentialsUnencodable(e.encoding)
        }
        if (!loggedIn) return SessionOpening.LoginRefused(client.replyString.trim())
        client.enterLocalPassiveMode()
        if (!client.setFileType(FTP.BINARY_FILE_TYPE)) return SessionOpening.BinaryTypeRefused(client.replyString.trim())
        if (!FtpListingFormat.isReadable(client)) return SessionOpening.ListingFormatUnknown
        return SessionOpening.Opened
    }

    private suspend fun failedOpening(client: SessionFtpClient, cause: IOException): SessionOpening = when {
        stateMutex.withLock { isClosed } -> SessionOpening.ClosedWhileOpening
        cause is FTPConnectionClosedException && client.replyCode == FTPReply.SERVICE_NOT_AVAILABLE -> SessionOpening.ServiceUnavailable(client.replyString.trim())
        else -> SessionOpening.IoFailed(cause)
    }

    private fun closeQuietly(client: SessionFtpClient) {
        if (client.isConnected) runCatching { client.logout() }
        runCatching { client.disconnect() }
    }

    suspend fun markLoggedIn(home: String?): Boolean = stateMutex.withLock {
        if (isClosed) return@withLock false
        client.recordLogin(home)
        isLoggedIn = true
        true
    }

    private suspend fun markConnectionDropped() {
        val wasLoggedIn = stateMutex.withLock { isLoggedIn.also { isLoggedIn = false } }
        if (wasLoggedIn) onLost()
    }

    suspend fun close(): Unit = withContext(ioDispatcher) {
        stateMutex.withLock {
            isClosed = true
            isLoggedIn = false
        }
        if (ioMutex.tryLock()) {
            try {
                closeQuietly(client)
                sockets.closeAll()
            } finally {
                ioMutex.unlock()
            }
        } else {
            sockets.closeAll()
            ioMutex.withLock { runCatching { client.disconnect() } }
        }
    }

    companion object {
        const val IO_TIMEOUT_MILLIS = 15_000
        private const val CONNECT_TIMEOUT_MS = 10_000
    }
}

internal fun connectionFailureReason(cause: IOException): FailureReason =
    if (cause is FTPConnectionClosedException) FailureReason.ConnectionClosed
    else FailureReason.NoResponse(cause.message ?: cause.javaClass.simpleName)
