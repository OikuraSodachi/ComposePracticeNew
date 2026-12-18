package com.todokanai.composepracticenew.data.ftp

import java.io.Closeable
import java.io.IOException

internal sealed interface DataConnectionOpening<out S : Closeable> {

    data class Opened<S : Closeable>(val connection: DataConnection<S>) : DataConnectionOpening<S>

    data object Refused : DataConnectionOpening<Nothing>

    data class NotConnected(val cause: IOException) : DataConnectionOpening<Nothing>
}

internal class DataConnection<S : Closeable>(val stream: S, private val sockets: List<WriteBoundedSocket>) {

    fun finish() = stream.close()

    fun abort() {
        sockets.forEach { it.abort() }
        runCatching { stream.close() }
    }
}
