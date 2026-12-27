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
    descriptorOf(socket).use { descriptor ->
        setOption(descriptor, OsConstants.IPPROTO_TCP, TCP_KEEPIDLE, CONTROL_KEEPALIVE_SECONDS)
        setOption(descriptor, OsConstants.IPPROTO_TCP, TCP_KEEPINTVL, CONTROL_KEEPALIVE_SECONDS)
        setOption(descriptor, OsConstants.SOL_SOCKET, OsConstants.SO_KEEPALIVE, 1)
    }
}

private fun descriptorOf(socket: Socket): ParcelFileDescriptor {
    val descriptor: ParcelFileDescriptor? = try {
        ParcelFileDescriptor.fromSocket(socket)
    } catch (e: UncheckedIOException) {
        throw e.cause ?: IOException(e)
    }
    return descriptor ?: throw SocketException("Socket is closed")
}

private fun setOption(descriptor: ParcelFileDescriptor, level: Int, option: Int, value: Int) {
    try {
        Os.setsockoptInt(descriptor.fileDescriptor, level, option, value)
    } catch (e: ErrnoException) {
        throw IOException(e.message, e)
    }
}
