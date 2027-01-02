package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult
import java.io.Closeable

internal interface FtpCommandSession {

    suspend fun <T> withConnectedClient(block: suspend (FtpCommandClient) -> IoResult.SingleResult<T>): IoResult.SingleResult<T>
}

internal interface FtpDataCommandSession {

    fun <S : Closeable> openDataConnection(open: () -> S?): DataConnectionOpening<S>

    suspend fun endUnusableSession()

    suspend fun isReady(): Boolean
}
