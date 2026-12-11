package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult
import java.io.Closeable

internal interface FtpCommandSession {

    suspend fun <T> withConnectedClient(block: suspend (FtpCommandClient) -> IoResult<T>): IoResult<T>
}

/** 데이터 연결을 쓰는 명령([DataCommandRunner])이 세션에 요구하는 역할. 모두 잠금을 쥔 [FtpCommandSession.withConnectedClient] 블록 안에서 호출한다. */
internal interface FtpDataCommandSession {

    /**
     * 데이터 연결을 쓰는 명령의 데이터 스트림을 연다.
     * @param open 데이터 스트림을 여는 명령. 서버가 거부하면 null을 돌려준다
     * @return 열린 데이터 연결, 서버의 거부, 또는 데이터 소켓을 연결하지 못함
     */
    fun <S : Closeable> openDataConnection(open: () -> S?): DataConnectionOpening<S>

    suspend fun endUnusableSession()

    suspend fun isReady(): Boolean
}
