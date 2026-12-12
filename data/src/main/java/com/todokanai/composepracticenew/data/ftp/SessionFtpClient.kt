package com.todokanai.composepracticenew.data.ftp

import org.apache.commons.net.ProtocolCommandEvent
import org.apache.commons.net.ProtocolCommandListener
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPCmd
import java.io.IOException
import java.io.InputStream

/** 목록도 전송처럼 데이터 스트림을 직접 열어 [DataCommandRunner]로 다룬다 — 데이터 연결의 실패와 완료 응답의 실패를 구분하도록. 기록하는 값은 세션의 ioMutex를 쥔 쪽만 읽고 쓴다. */
internal open class SessionFtpClient : FTPClient(), FtpCommandClient {

    final override var workingDirectory: String? = null
        private set

    final override var homeDirectory: String? = null
        private set

    final override var lastSentCommand: String? = null
        private set

    init {
        // commons-net의 데이터 연결 열기는 준비 명령(PASV·EPSV·REST)이 거부돼도 명령 거부와 같은 null을 돌려주므로, 거부된 명령을 알려면 보낸 명령을 기록해야 한다
        addProtocolCommandListener(object : ProtocolCommandListener {
            override fun protocolCommandSent(event: ProtocolCommandEvent) {
                lastSentCommand = event.command
            }

            override fun protocolReplyReceived(event: ProtocolCommandEvent) {}
        })
    }

    fun recordLogin(home: String?) {
        homeDirectory = home
        workingDirectory = home
    }

    final override fun changeDirectory(pathname: String): Boolean =
        changeWorkingDirectory(pathname).also { changed -> if (changed) workingDirectory = pathname }

    override fun sendMlst(pathname: String): Int = sendCommand(FTPCmd.MLST, pathname)

    override fun openListStream(): InputStream? = openStream(FTPCmd.LIST, argument = null)

    override fun openMlsdStream(pathname: String): InputStream? = openStream(FTPCmd.MLSD, pathname)

    /** 스트림을 닫으면 데이터 소켓도 닫히므로 소켓은 따로 돌려주지 않는다. */
    private fun openStream(command: FTPCmd, argument: String?): InputStream? {
        val socket = _openDataConnection_(command, argument) ?: return null
        return try {
            socket.getInputStream()
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw e
        }
    }
}
