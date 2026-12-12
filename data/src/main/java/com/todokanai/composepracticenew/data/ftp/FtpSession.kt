package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean

/** 한 번 연 세션은 다시 접속하지 않는다 — 닫히거나 끊긴 세션은 다시 쓰지 않고, 새 접속은 새 세션 객체가 맡는다(#436). 그래서 이 세션에 보낸 명령은 이 세션의 서버에만 간다. 잠금 규칙: 로그인·종료 상태 플래그는 stateMutex, FTP 명령 I/O는 ioMutex로 직렬화한다. 서버가 응답하지 않아도 명령이 잠금을 쥔 채 끝없이 기다리지 않도록, [client]의 모든 소켓 읽기·쓰기 한 번에 [ioTimeoutMillis]의 상한을 건다. 능동 모드 데이터 연결은 상한을 걸 수 없어 열지 않는다([PassiveOnlyServerSocketFactory]). @param client 목록 조회도 데이터 스트림을 직접 열어야 하므로([DataCommandRunner]) [SessionFtpClient]다. */
internal class FtpSession(
    private val client: SessionFtpClient,
    ioTimeoutMillis: Int = IO_TIMEOUT_MILLIS,
    private val onLost: suspend () -> Unit = {}
) : FtpCommandSession, FtpDataCommandSession {

    init {
        // 0 이하는 상한이 아니다 — SO_TIMEOUT 0은 무제한 읽기, 쓰기 감시는 즉시 닫기, 음수는 setSoTimeout이 거부한다
        require(ioTimeoutMillis > 0) { "ioTimeoutMillis must be positive: $ioTimeoutMillis" }
    }

    private val stateMutex = Mutex()
    /** [close]는 이 lock을 기다리지 않고 진행 중 I/O의 소켓을 닫아 즉시 중단한다. */
    private val ioMutex = Mutex()
    /** stateMutex 안에서만 읽고 쓴다. */
    private var isLoggedIn = false
    /** stateMutex 안에서만 읽고 쓴다. */
    private var isClosed = false
    private val openRequested = AtomicBoolean(false)
    /** [close]가 잠금 밖에서 FTPClient를 건드리지 않고 진행 중 I/O를 깨우려고 닫는다. */
    private val sockets = AbortableSocketFactory(writeTimeoutMillis = ioTimeoutMillis.toLong()).also { client.setSocketFactory(it) }

    init {
        // 쓰기 상한은 [sockets]가 만든 소켓이 건다. 읽기 상한은 FTPClient가 소켓을 열 때 SO_TIMEOUT으로 건다 — 제어 연결은 접속할 때(defaultTimeout), 데이터 연결은 열 때(dataTimeout)
        client.defaultTimeout = ioTimeoutMillis
        client.setDataTimeout(Duration.ofMillis(ioTimeoutMillis.toLong()))
        // 능동 모드 데이터 소켓은 서버 소켓의 accept로 만들어져 [sockets]를 거치지 않는다 — 상한 없이 막히지 않도록 열지 못하게 한다
        client.setServerSocketFactory(PassiveOnlyServerSocketFactory())
    }

    override suspend fun isReady(): Boolean = stateMutex.withLock { client.isConnected && isLoggedIn }

    suspend fun <T> withClient(block: suspend (SessionFtpClient) -> T): T = ioMutex.withLock { block(client) }

    /** 이 블록이 던진 IOException은 응답을 읽다 실패한 것이다 — 늦게 온 응답이 다음 명령의 응답으로 읽혀 순서가 어긋날 수 있고 commons-net에는 이를 다시 맞출 방법이 없으므로 세션을 끝낸다. 구현 오류는 명령이 어디까지 진행됐는지 알 수 없어 같은 이유로 세션을 끝내고 전파한다. 그래서 [block] 안에서 세션을 유지할 실패는 결과로 돌려줘야 한다. IOException의 출처는 구분할 수 없으므로 로컬 파일 I/O는 [block] 밖에서 하거나, [DataCommandRunner.run]의 exchange에서만 한다. */
    override suspend fun <T> withConnectedClient(block: suspend (FtpCommandClient) -> IoResult<T>): IoResult<T> = withClient { client ->
        if (!isReady()) return@withClient IoResult.ConnectionLost(FailureReason.NotConnected)
        try {
            block(client)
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

    /** 데이터 소켓을 연결하지 못한 실패만 결과로 돌려준다 — 명령을 보내기 전이라 응답 순서가 유지된다(#267). 연결한 뒤의 실패(REST·명령의 응답, 원격 주소 확인)는 명령의 응답이 남았을 수 있으므로 예외로 전파한다. */
    override fun <S : Closeable> openDataConnection(open: () -> S?): DataConnectionOpening<S> {
        val opened = mutableListOf<WriteBoundedSocket>()
        val stream = try {
            sockets.capturing(opened, open)
        } catch (e: IOException) {
            if (!isDataSocketUnconnected(opened)) throw e
            // commons-net은 연결하지 못한 데이터 소켓을 닫지 않는다
            opened.forEach { runCatching { it.close() } }
            return DataConnectionOpening.NotConnected(e)
        }
        return if (stream == null) DataConnectionOpening.Refused else DataConnectionOpening.Opened(DataConnection(stream, opened))
    }

    /**
     * 한 번 연결된 소켓은 닫혀도 연결된 것으로 남으므로([java.net.Socket.isConnected]), 연결한 뒤의 실패와 섞이지 않는다.
     */
    private fun isDataSocketUnconnected(opened: List<WriteBoundedSocket>): Boolean =
        opened.isNotEmpty() && opened.none { it.isConnected }

    /** 취소된 코루틴에서도 끝까지 실행한다 — 상태 잠금을 기다리다 취소로 멈추면 쓸 수 없는 세션이 로그인 상태로 남는다. */
    override suspend fun endUnusableSession() {
        withContext(NonCancellable) {
            markConnectionDropped()
            runCatching { client.disconnect() }
        }
    }

    /** 로그인 직후의 현재 디렉터리를 홈으로 기록한다 — 연결 확인은 디렉터리를 옮기지 않으므로 그때의 현재 디렉터리가 홈이다. 접속·응답 읽기는 막히는 소켓 I/O라 코루틴 취소를 듣지 않으므로, 취소되면 이 세션을 닫아(소켓을 닫아) 바로 끝낸다. */
    suspend fun open(endpoint: FtpEndpoint): SessionOpening {
        check(openRequested.compareAndSet(false, true)) { "FtpSession can be opened only once" }
        return coroutineScope {
            val opening = async(Dispatchers.IO) { withClient { client -> openOn(client, endpoint) } }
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
            // 응답 읽기의 상한은 세션이 정해 둔 값([ioTimeoutMillis])으로 접속할 때 걸린다
            client.connect(ftpServerOf(endpoint.address), endpoint.port)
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

    private fun loginAndCheck(client: SessionFtpClient, endpoint: FtpEndpoint): SessionOpening {
        if (!client.login(endpoint.userId, endpoint.password)) return SessionOpening.LoginRefused(client.replyString.trim())
        client.enterLocalPassiveMode()
        if (!client.setFileType(FTP.BINARY_FILE_TYPE)) return SessionOpening.BinaryTypeRefused(client.replyString.trim())
        if (!FtpListingFormat.isReadable(client)) return SessionOpening.ListingFormatUnknown
        return SessionOpening.Opened
    }

    /**
     * 여는 도중 난 IOException을 결과로 바꾼다. 종료 요청으로 소켓이 닫힌 실패는 닫힘으로, 접속 인사·응답의 421(commons-net이
     * [FTPConnectionClosedException]으로 던진다)은 서버의 거부로 본다.
     */
    private suspend fun failedOpening(client: SessionFtpClient, cause: IOException): SessionOpening = when {
        stateMutex.withLock { isClosed } -> SessionOpening.ClosedWhileOpening
        cause is FTPConnectionClosedException && client.replyCode == FTPReply.SERVICE_NOT_AVAILABLE -> SessionOpening.ServiceUnavailable(client.replyString.trim())
        else -> SessionOpening.IoFailed(cause)
    }

    /** 이미 닫혔거나 응답이 없어도 실패를 알리지 않는다 — 연결을 남기지 않는 것이 목적이다. */
    private fun closeQuietly(client: SessionFtpClient) {
        if (client.isConnected) runCatching { client.logout() }
        runCatching { client.disconnect() }
    }

    /** 종료 요청과 같은 잠금 안에서 판단하므로, 여는 작업과 겹친 종료 요청이 로그인 상태로 뒤집히지 않는다. */
    suspend fun markLoggedIn(home: String?): Boolean = stateMutex.withLock {
        if (isClosed) return@withLock false
        client.recordLogin(home)
        isLoggedIn = true
        true
    }

    /**
     * 서버 쪽에서 끊긴 세션의 로그인 상태를 해제한다. 진행 중인 작업은 다음 명령에서 [withConnectedClient]가 끊김으로 알린다.
     * 로그인된 세션이 끊긴 경우에만 [onLost]를 부른다 — 앱이 먼저 닫은 세션([close])의 진행 중 명령이 소켓이 닫혀 실패한 것은 끊김이 아니다.
     */
    private suspend fun markConnectionDropped() {
        val wasLoggedIn = stateMutex.withLock { isLoggedIn.also { isLoggedIn = false } }
        if (wasLoggedIn) onLost()
    }

    /** 진행 중인 명령이 있으면 그 명령이 쓰는 소켓만 중단으로 닫고, 잠금 밖에서 명령을 보내거나 내부 상태를 바꾸지 않는다 — 그 명령이 IOException을 받아 자기 잠금 안에서 세션을 정리한다. 로그아웃은 네트워크 I/O이므로 부르는 쪽의 스레드(화면의 Main 등)와 무관하게 IO 스레드에서 한다. */
    suspend fun close(): Unit = withContext(Dispatchers.IO) {
        stateMutex.withLock {
            isClosed = true
            isLoggedIn = false
        }
        if (ioMutex.tryLock()) {
            try {
                closeQuietly(client)
                // 아직 잠금을 얻지 못한 여는 작업이 뒤이어 소켓을 만들어도 바로 닫히게 한다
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
        /** 소켓 읽기·쓰기 한 번을 기다리는 기본 상한(ms). FileZilla의 기본 무응답 제한(20초)과 비슷한 수준이다. */
        const val IO_TIMEOUT_MILLIS = 15_000
        private const val CONNECT_TIMEOUT_MS = 10_000
    }
}

internal fun connectionFailureReason(cause: IOException): FailureReason =
    if (cause is FTPConnectionClosedException) FailureReason.ConnectionClosed
    else FailureReason.NoResponse(cause.message ?: cause.javaClass.simpleName)
