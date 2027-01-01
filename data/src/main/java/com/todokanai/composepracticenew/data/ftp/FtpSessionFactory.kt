package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteStorageItem
import kotlinx.coroutines.CoroutineDispatcher
import java.net.Socket
import javax.inject.Inject

internal class FtpSessionFactory(
    private val ioDispatcher: CoroutineDispatcher,
    private val newClient: () -> SessionFtpClient,
    private val ioTimeoutMillis: Int = FtpSession.IO_TIMEOUT_MILLIS,
    private val enableKeepAlive: (Socket) -> Unit = ::enableControlKeepAlive
) {

    @Inject constructor(@IoDispatcher ioDispatcher: CoroutineDispatcher) : this(ioDispatcher, ::SessionFtpClient)

    fun create(onLost: suspend () -> Unit = {}): FtpSession = FtpSession(newClient(), ioDispatcher, ioTimeoutMillis, enableKeepAlive, onLost)
}

internal fun ftpEndpointOf(server: RemoteStorageItem): FtpEndpoint = when (val settings = server.settings) {
    is RemoteProtocolSettings.Ftp -> FtpEndpoint(server.address, server.port, server.userId, server.password, settings.encoding)
}
