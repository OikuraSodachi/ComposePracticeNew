package com.todokanai.composepracticenew.data.ftp

import java.net.InetAddress
import java.net.ServerSocket
import javax.net.ServerSocketFactory

internal class PassiveOnlyServerSocketFactory : ServerSocketFactory() {

    override fun createServerSocket(): ServerSocket = refuse()

    override fun createServerSocket(port: Int): ServerSocket = refuse()

    override fun createServerSocket(port: Int, backlog: Int): ServerSocket = refuse()

    override fun createServerSocket(port: Int, backlog: Int, ifAddress: InetAddress?): ServerSocket = refuse()

    private fun refuse(): Nothing =
        throw IllegalStateException("Active-mode data connections are not supported; call enterLocalPassiveMode() first")
}
