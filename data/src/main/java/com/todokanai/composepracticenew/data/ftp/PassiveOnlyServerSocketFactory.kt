package com.todokanai.composepracticenew.data.ftp

import java.net.InetAddress
import java.net.ServerSocket
import javax.net.ServerSocketFactory

/** FTPClient는 능동 모드 데이터 연결만 이 팩토리의 서버 소켓으로 받는다. 그렇게 받은 소켓은 [AbortableSocketFactory]를 거치지 않아 쓰기 상한도, 잠금 밖 종료도 받지 않으므로 지원 범위는 수동 모드다. */
internal class PassiveOnlyServerSocketFactory : ServerSocketFactory() {

    override fun createServerSocket(): ServerSocket = refuse()

    override fun createServerSocket(port: Int): ServerSocket = refuse()

    override fun createServerSocket(port: Int, backlog: Int): ServerSocket = refuse()

    override fun createServerSocket(port: Int, backlog: Int, ifAddress: InetAddress?): ServerSocket = refuse()

    private fun refuse(): Nothing =
        throw IllegalStateException("Active-mode data connections are not supported; call enterLocalPassiveMode() first")
}
