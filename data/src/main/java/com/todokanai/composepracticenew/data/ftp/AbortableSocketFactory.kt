package com.todokanai.composepracticenew.data.ftp

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import javax.net.SocketFactory

/**
 * FTPClient는 제어 연결과 수동 모드 데이터 연결을 모두 설정된 소켓 팩토리로 만든다. 소켓을 닫으면 그 소켓에서 I/O를 기다리던 스레드는 SocketException을 받는다([Socket.close]). FTPClient의 `disconnect()`는 내부 스트림 필드를 null로 바꿔 다른 스레드의 명령이 NullPointerException으로 끝나게 하므로, 다른 스레드에서는 이 팩토리로 소켓만 닫는다. 만드는 소켓은 쓰기마다 제한 시간이 걸린 [WriteBoundedSocket]이다 — 읽기 제한 시간은 FTPClient가 소켓마다 SO_TIMEOUT으로 건다.
 */
internal class AbortableSocketFactory(private val writeTimeoutMillis: Long) : SocketFactory() {

    /** 명령 스레드가 더하고 종료 요청 스레드가 닫으므로 동시성 집합으로 둔다. */
    private val sockets: MutableSet<WriteBoundedSocket> = ConcurrentHashMap.newKeySet()
    /** 스레드마다 따로 두어 다른 스레드가 만든 소켓은 섞이지 않는다. */
    private val captured = ThreadLocal<MutableList<WriteBoundedSocket>>()
    @Volatile private var isClosed = false

    override fun createSocket(): Socket = track(WriteBoundedSocket(writeTimeoutMillis))

    override fun createSocket(host: String, port: Int): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        connected(InetSocketAddress(host, port), InetSocketAddress(localHost, localPort))

    override fun createSocket(host: InetAddress, port: Int): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        connected(InetSocketAddress(address, port), InetSocketAddress(localAddress, localPort))

    /**
     * 닫은 세션은 다시 열리지 않으므로([FtpSession]) 되돌리지 않는다 — 소켓이 아직 없을 때(호스트 이름을 찾는 중 등) 닫아도 그 뒤의 접속이 끝까지 진행되지 않는다.
     */
    fun closeAll() {
        isClosed = true
        sockets.removeIf { socket ->
            socket.abort()
            true
        }
    }

    /**
     * [open]을 실행하는 동안 이 스레드에서 만든 소켓을 [opened]에 모은다. [open]이 예외로 끝나도 그때까지 만든 소켓은 [opened]에 남는다.
     * 전송 명령이 데이터 스트림을 열며 만든 데이터 소켓을 집어내는 데 쓴다 — FTPClient는 데이터 소켓을 내주지 않는다.
     * @param opened 만든 소켓을 모을 목록
     * @param open 소켓을 만들 수 있는 동작. 스레드를 바꾸지 않고 끝까지 실행된다
     * @return [open]의 결과
     */
    fun <T> capturing(opened: MutableList<WriteBoundedSocket>, open: () -> T): T {
        captured.set(opened)
        try {
            return open()
        } finally {
            captured.remove()
        }
    }

    private fun connected(remote: InetSocketAddress, local: InetSocketAddress? = null): Socket {
        val socket = createSocket()
        try {
            if (local != null) socket.bind(local)
            socket.connect(remote)
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
        return socket
    }

    /**
     * 이미 닫힌 소켓은 함께 잊어 목록 조회·전송마다 데이터 소켓이 쌓이지 않게 한다.
     */
    private fun track(socket: WriteBoundedSocket): Socket {
        sockets.removeIf { it.isClosed }
        sockets += socket
        captured.get()?.add(socket)
        // 기억한 뒤에 확인한다 — [closeAll]과 겹쳐도 둘 중 한쪽이 이 소켓을 닫는다
        if (isClosed) socket.abort()
        return socket
    }
}
