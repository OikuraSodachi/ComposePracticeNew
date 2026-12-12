package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult
import java.io.Closeable

internal interface FtpCommandSession {

    suspend fun <T> withConnectedClient(block: suspend (FtpCommandClient) -> IoResult<T>): IoResult<T>
}

/** 모두 잠금을 쥔 [FtpCommandSession.withConnectedClient] 블록 안에서 호출한다. */
internal interface FtpDataCommandSession {

    fun <S : Closeable> openDataConnection(open: () -> S?): DataConnectionOpening<S>

    suspend fun endUnusableSession()

    suspend fun isReady(): Boolean
}
