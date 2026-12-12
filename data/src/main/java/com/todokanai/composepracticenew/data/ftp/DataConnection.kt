package com.todokanai.composepracticenew.data.ftp

import java.io.Closeable
import java.io.IOException

internal sealed interface DataConnectionOpening<out S : Closeable> {

    data class Opened<S : Closeable>(val connection: DataConnection<S>) : DataConnectionOpening<S>

    data object Refused : DataConnectionOpening<Nothing>

    /**
     * 수동 모드 데이터 소켓을 서버가 알려준 주소에 연결하지 못했다(방화벽·NAT가 막은 경우 등).
     * commons-net은 데이터 소켓을 연결한 뒤에야 명령을 보내므로, 명령은 보내지 않았고 기다릴 응답도 없다.
     */
    data class NotConnected(val cause: IOException) : DataConnectionOpening<Nothing>
}

/**
 * stream 모드에서 데이터 연결을 닫는 것은 파일 끝을 알리는 신호이므로(RFC 959 §3.4.1), 중단을 같은 닫기로 알리면 서버는 잘린 업로드를 다 받은 파일로 저장한다.
 */
internal class DataConnection<S : Closeable>(val stream: S, private val sockets: List<WriteBoundedSocket>) {

    fun finish() = stream.close()

    /** 보내지 못한 데이터를 버리고 연결을 리셋해, 서버가 중단을 파일 끝과 구분하게 한다. */
    fun abort() {
        sockets.forEach { it.abort() }
        // 소켓을 먼저 리셋했으므로 스트림을 닫으며 남은 버퍼를 보내려는 쓰기는 실패하고 버려진다
        runCatching { stream.close() }
    }
}
