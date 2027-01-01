package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.repository.ConnectionLossNotices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.fail
import java.io.Closeable
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

internal class SessionManagerFixture(keepAliveIntervalMillis: Long = 60_000) : Closeable {

    val notices = ConnectionLossNotices()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val clients = CopyOnWriteArrayList<SessionFtpClient>()
    @Volatile var clientFactory: () -> SessionFtpClient = { SessionFtpClient() }
    @Volatile var enableKeepAlive: (Socket) -> Unit = {}
    private val sessionFactory = FtpSessionFactory(Dispatchers.IO, { clientFactory().also { clients += it } }, ScriptedFtpServer.TIMEOUT_MILLIS, { enableKeepAlive(it) })
    val manager = FtpSessionManager(notices, scope, Dispatchers.IO, sessionFactory, keepAliveIntervalMillis)
    val operationSessions = FtpOperationSessions(sessionFactory, Dispatchers.IO, keepAliveIntervalMillis)
    private val servers = mutableListOf<ScriptedFtpServer>()

    fun server(
        script: Map<String, (ScriptedFtpServer.Exchange) -> Unit> = emptyMap(),
        greeting: (Int) -> String? = { "220 ready" }
    ): ScriptedFtpServer = ScriptedFtpServer(script, greeting).also { servers += it }

    fun itemOf(server: ScriptedFtpServer, name: String = "server"): RemoteStorageItem =
        RemoteStorageItem(name = name, address = server.host, port = server.port, userId = "user", password = "password", settings = RemoteProtocolSettings.Ftp("UTF-8"))

    fun connect(server: ScriptedFtpServer, name: String = "server"): ConnectResult = runBlocking { manager.connect(itemOf(server, name)) }

    override fun close() {
        runBlocking { manager.disconnect() }
        scope.cancel()
        clients.forEach { runCatching { it.disconnect() } }
        servers.forEach { it.close() }
    }
}

internal fun awaitUntil(description: String, condition: () -> Boolean) {
    val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(ScriptedFtpServer.TIMEOUT_MILLIS.toLong())
    while (!condition()) {
        if (System.nanoTime() > deadline) fail("기한 안에 $description 않았다")
        Thread.sleep(5)
    }
}

internal fun managerConnectedWith(client: FakeFtpClient): FtpSessionManager =
    FtpSessionManager(ConnectionLossNotices(), TestScope(), Dispatchers.IO, FtpSessionFactory(Dispatchers.IO, { client })).also { manager ->
        val server = RemoteStorageItem(name = "server", address = "host", port = 21, userId = "user", password = "password", settings = RemoteProtocolSettings.Ftp("UTF-8"))
        check(runBlocking { manager.connect(server) } == ConnectResult.Connected)
    }

internal fun unconnectedManager(): FtpSessionManager = FtpSessionManager(ConnectionLossNotices(), TestScope(), Dispatchers.IO, FtpSessionFactory(Dispatchers.IO, { FakeFtpClient() }))
