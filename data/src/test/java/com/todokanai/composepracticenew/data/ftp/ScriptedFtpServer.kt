package com.todokanai.composepracticenew.data.ftp

import java.io.Closeable
import java.io.Writer
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

internal class ScriptedFtpServer(
    script: Map<String, (Exchange) -> Unit> = emptyMap(),
    private val greeting: (connectionIndex: Int) -> String? = { "220 ready" }
) : Closeable {

    class Exchange(val data: ServerSocket, val connectionIndex: Int, private val writer: Writer) {
        var argument: String = ""
            internal set
        internal var hungUp = false
            private set

        fun send(line: String) {
            writer.write("$line\r\n")
            writer.flush()
        }

        fun hangUp() {
            hungUp = true
        }
    }

    private val control = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val data = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val handlers: Map<String, (Exchange) -> Unit> = defaultHandlers() + script
    private val _received = CopyOnWriteArrayList<String>()
    @Volatile var connectionCount = 0
        private set
    val received: List<String> get() = _received
    val host: String get() = control.inetAddress.hostAddress
    val port: Int get() = control.localPort
    private val worker = thread(isDaemon = true) { runCatching { serve() } }

    private fun serve() {
        var connectionIndex = 0
        while (!control.isClosed) {
            val socket = control.accept()
            val index = connectionIndex++
            connectionCount = connectionIndex
            thread(isDaemon = true) { runCatching { socket.use { serveConnection(it, index) } } }
        }
    }

    private fun serveConnection(socket: Socket, connectionIndex: Int) {
        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
        val exchange = Exchange(data, connectionIndex, socket.getOutputStream().bufferedWriter(Charsets.US_ASCII))
        val hello = greeting(connectionIndex)
        if (hello == null) {
            reader.readLine()
            return
        }
        exchange.send(hello)
        if (hello.startsWith("421")) return
        while (!exchange.hungUp) {
            val line = reader.readLine() ?: return
            val command = line.substringBefore(' ').uppercase()
            exchange.argument = line.substringAfter(' ', "")
            _received.add(command)
            if (command == "QUIT") return exchange.send("221 Bye")
            handlers[command]?.invoke(exchange) ?: exchange.send("502 Command not implemented")
        }
    }

    private fun defaultHandlers(): Map<String, (Exchange) -> Unit> = mapOf(
        "USER" to { it.send("331 Password required") },
        "PASS" to { it.send("230 Logged in") },
        "TYPE" to { it.send("200 Type set") },
        "SYST" to { it.send("215 UNIX Type: L8") },
        "CWD" to { it.send("250 Directory changed") },
        "PWD" to { it.send("257 \"/\" is the current directory") },
        "PASV" to { it.send("227 Entering Passive Mode (127,0,0,1,${data.localPort / 256},${data.localPort % 256})") },
    )

    override fun close() {
        control.close()
        data.close()
        worker.join(TIMEOUT_MILLIS.toLong())
    }

    companion object {
        const val TIMEOUT_MILLIS = 5_000
    }
}
