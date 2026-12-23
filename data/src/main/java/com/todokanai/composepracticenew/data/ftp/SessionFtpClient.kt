package com.todokanai.composepracticenew.data.ftp

import org.apache.commons.net.ProtocolCommandEvent
import org.apache.commons.net.ProtocolCommandListener
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPCmd
import java.io.IOException
import java.io.InputStream
import java.net.Socket

internal open class SessionFtpClient : FTPClient(), FtpCommandClient {

    final override var workingDirectory: String? = null
        private set

    final override var homeDirectory: String? = null
        private set

    final override var lastSentCommand: String? = null
        private set

    init {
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

    override fun sendCommand(command: String, args: String?): Int {
        requireEncodable(args)
        return super.sendCommand(command, args)
    }

    override fun rename(from: String, to: String): Boolean {
        requireEncodable(to)
        return super.rename(from, to)
    }

    override fun _openDataConnection_(command: String, arg: String?): Socket? {
        requireEncodable(arg)
        return super._openDataConnection_(command, arg)
    }

    private fun requireEncodable(argument: String?) {
        if (argument != null && !isEncodable(argument, controlEncoding)) throw UnencodableCommandException(controlEncoding)
    }

    override fun sendMlst(pathname: String): Int = sendCommand(FTPCmd.MLST, pathname)

    override fun openListStream(): InputStream? = openStream(FTPCmd.LIST, argument = null)

    override fun openMlsdStream(pathname: String): InputStream? = openStream(FTPCmd.MLSD, pathname)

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
