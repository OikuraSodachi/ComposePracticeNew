package com.todokanai.composepracticenew.data.ftp

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.IOException
import java.io.UncheckedIOException
import java.net.Socket
import java.net.SocketException

internal const val CONTROL_KEEPALIVE_SECONDS = 30

private const val TCP_KEEPIDLE = 4
private const val TCP_KEEPINTVL = 5

internal fun enableControlKeepAlive(socket: Socket) {
    socket.keepAlive = true
    descriptorOf(socket).use { descriptor ->
        setTcpOption(descriptor, TCP_KEEPIDLE, CONTROL_KEEPALIVE_SECONDS)
        setTcpOption(descriptor, TCP_KEEPINTVL, CONTROL_KEEPALIVE_SECONDS)
    }
}

private fun descriptorOf(socket: Socket): ParcelFileDescriptor {
    val descriptor: ParcelFileDescriptor? = try {
        ParcelFileDescriptor.fromSocket(socket)
    } catch (e: UncheckedIOException) {
        throw IOException(e.message, e)
    }
    return descriptor ?: throw SocketException("Socket is closed")
}

private fun setTcpOption(descriptor: ParcelFileDescriptor, option: Int, value: Int) {
    try {
        Os.setsockoptInt(descriptor.fileDescriptor, OsConstants.IPPROTO_TCP, option, value)
    } catch (e: ErrnoException) {
        throw IOException(e.message, e)
    }
}
