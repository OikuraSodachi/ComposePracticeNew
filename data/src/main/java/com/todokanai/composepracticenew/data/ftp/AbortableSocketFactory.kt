package com.todokanai.composepracticenew.data.ftp

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import javax.net.SocketFactory

internal class AbortableSocketFactory(private val writeTimeoutMillis: Long) : SocketFactory() {

    private val sockets: MutableSet<WriteBoundedSocket> = ConcurrentHashMap.newKeySet()
    private val captured = ThreadLocal<MutableList<WriteBoundedSocket>>()
    @Volatile private var isClosed = false

    override fun createSocket(): Socket = track(WriteBoundedSocket(writeTimeoutMillis))

    override fun createSocket(host: String, port: Int): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        connected(InetSocketAddress(host, port), InetSocketAddress(localHost, localPort))

    override fun createSocket(host: InetAddress, port: Int): Socket = connected(InetSocketAddress(host, port))

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        connected(InetSocketAddress(address, port), InetSocketAddress(localAddress, localPort))

    fun closeAll() {
        isClosed = true
        sockets.removeIf { socket ->
            socket.abort()
            true
        }
    }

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

    private fun track(socket: WriteBoundedSocket): Socket {
        sockets.removeIf { it.isClosed }
        sockets += socket
        captured.get()?.add(socket)
        if (isClosed) socket.abort()
        return socket
    }
}
