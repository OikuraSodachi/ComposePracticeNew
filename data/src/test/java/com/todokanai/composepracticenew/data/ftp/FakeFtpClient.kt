package com.todokanai.composepracticenew.data.ftp

import org.apache.commons.net.ftp.FTPCmd
import org.apache.commons.net.ftp.FTPReply
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

internal sealed interface ServerBehavior {
    data class Refuse(val code: Int, val text: String) : ServerBehavior

    data class Fail(val error: Exception) : ServerBehavior

    data class RefuseAfterData(val code: Int, val text: String) : ServerBehavior
}

internal class FakeFtpClient : SessionFtpClient() {
    var serverBehaviors: Map<String, ServerBehavior> = emptyMap()
    var remoteFiles: List<String> = emptyList()
    var remoteDirectories: List<String> = emptyList()
    var listHeaderLines: List<String> = emptyList()
    var features: Set<String> = emptySet()
    var mlsdListings: Map<String, List<String>> = emptyMap()
    var mlsdListingOf: (String) -> List<String>? = { mlsdListings[it] }
    var listingEncoding: String? = null
    val listRequests = mutableListOf<String>()
    var streamContent: ByteArray? = null
    var streamRefusal: ServerBehavior.Refuse = ServerBehavior.Refuse(550, "550 Permission denied")
    var streamReadFailure: Exception? = null
    var storeStreamOf: () -> OutputStream = { ByteArrayOutputStream() }
    var listingReadFailure: Exception? = null
    var listingLineEnd: String = "\r\n"
    var lastListingStream: InputStream? = null
        private set
    var listingCompletionFailure: Exception? = null
    @Volatile var onIsConnected: () -> Unit = {}
    var onCompletePending: () -> Boolean = { true }
    var onMlst: (String) -> List<String> = { listOf("500 MLST not understood") }
    var onChangeWorkingDirectory: (String) -> Boolean = { true }
    var onDeleteFile: (String) -> Boolean = { true }
    var onMakeDirectory: (String) -> Boolean = { true }
    var completePendingCalls = 0
    var listingCompletionCalls = 0
    var disconnectCalls = 0
    val sentCommands = mutableListOf<String>()
    val retrieveRequests = mutableListOf<String>()
    val deleteRequests = mutableListOf<String>()
    val removeDirectoryRequests = mutableListOf<String>()
    val storeRequests = mutableListOf<String>()
    val makeDirectoryRequests = mutableListOf<String>()
    val renameRequests = mutableListOf<Pair<String, String>>()
    private var lastReplyCode = 0
    private var lastReplyString = ""
    private var lastReplyLines: List<String> = emptyList()
    private var pendingListingReply: Pair<Int, String>? = null

    override fun isConnected(): Boolean {
        onIsConnected()
        return disconnectCalls == 0
    }
    override fun getReplyCode(): Int = lastReplyCode
    override fun getReplyString(): String = lastReplyString

    override fun disconnect() {
        disconnectCalls++
    }

    override fun connect(hostname: String, port: Int) {}
    override fun login(username: String, password: String): Boolean = true
    override fun setFileType(fileType: Int): Boolean = true
    override fun syst(): Int = 215
    override fun printWorkingDirectory(): String? = null

    override fun completePendingCommand(): Boolean {
        val listingReply = pendingListingReply ?: run {
            completePendingCalls++
            return onCompletePending()
        }
        listingCompletionCalls++
        pendingListingReply = null
        listingCompletionFailure?.let { throw it }
        reply(listingReply.first, listingReply.second)
        return FTPReply.isPositiveCompletion(listingReply.first)
    }

    override fun sendCommand(command: FTPCmd, args: String?): Int {
        if (command == FTPCmd.NOOP) {
            reply(200, "200 OK")
            return 200
        }
        check(command == FTPCmd.MLST) { "가짜 클라이언트가 처리하지 않는 명령: $command" }
        return respond("MLST", refused = {
            lastReplyLines = listOf(lastReplyString)
            lastReplyCode
        }) {
            lastReplyLines = onMlst(args.orEmpty())
            val code = lastReplyLines.first().take(3).toInt()
            reply(code, lastReplyLines.joinToString("\n"))
            code
        }
    }

    override fun getReplyStrings(): Array<String> = lastReplyLines.toTypedArray()

    override fun hasFeature(feature: String): Boolean = feature.uppercase(Locale.ROOT) in features

    override fun changeWorkingDirectory(pathname: String?): Boolean {
        listRequests += "CWD $pathname"
        return respond("CWD", refused = { false }) {
            if (onChangeWorkingDirectory(pathname.orEmpty())) completed(250, "250 Directory changed")
            else false.also { reply(550, "550 Permission denied") }
        }
    }

    override fun getSystemType(): String = SYSTEM_TYPE

    override fun openListStream(): InputStream? {
        listRequests += "LIST"
        return listingStream("LIST") {
            listHeaderLines + remoteDirectories.map { name -> unixListLine(DIRECTORY_MODE, size = 0, name) } + remoteFiles.map { name -> unixListLine(FILE_MODE, size = 1, name) }
        }
    }

    override fun openMlsdStream(pathname: String): InputStream? {
        listRequests += "MLSD $pathname"
        val lines = mlsdListingOf(pathname)
            ?: return respond("MLSD", refused = { null }) { reply(550, "550 No such directory"); null }
        return listingStream("MLSD") { lines }
    }

    override fun retrieveFileStream(remote: String): InputStream? {
        retrieveRequests += remote
        return respond("RETR", refused = { null }) {
            val content = streamContent ?: return@respond refuseStream()
            reply(150, "150 Opening data connection")
            val readFailure = streamReadFailure ?: return@respond ByteArrayInputStream(content)
            object : InputStream() {
                override fun read(): Int = throw readFailure
                override fun read(b: ByteArray, off: Int, len: Int): Int = throw readFailure
            }
        }
    }

    override fun storeFileStream(remote: String): OutputStream? =
        respond("STOR", refused = { null }) {
            storeRequests += remote
            if (streamContent == null) return@respond refuseStream()
            reply(150, "150 Opening data connection")
            storeStreamOf()
        }

    override fun deleteFile(pathname: String): Boolean {
        deleteRequests += pathname
        return respond("DELE", refused = { false }) {
            val deleted = onDeleteFile(pathname)
            if (deleted) reply(250, "250 Deleted") else reply(550, "550 Permission denied")
            deleted
        }
    }

    override fun removeDirectory(pathname: String): Boolean {
        removeDirectoryRequests += pathname
        return respond("RMD", refused = { false }) { completed(250, "250 Removed") }
    }

    override fun makeDirectory(pathname: String): Boolean {
        makeDirectoryRequests += pathname
        return respond("MKD", refused = { false }) {
            if (onMakeDirectory(pathname)) completed(257, "257 Created")
            else false.also { reply(550, "550 Permission denied") }
        }
    }

    override fun rename(from: String, to: String): Boolean {
        renameRequests += from to to
        return respond("RENAME", refused = { false }) { completed(250, "250 Renamed") }
    }

    private inline fun <T> respond(command: String, refused: () -> T, normal: () -> T): T {
        sentCommands += command
        fireCommandSent(command, command)
        return when (val behavior = serverBehaviors[command]) {
            null -> normal()
            is ServerBehavior.Refuse -> {
                reply(behavior.code, behavior.text)
                refused()
            }
            is ServerBehavior.Fail -> throw behavior.error
            is ServerBehavior.RefuseAfterData -> error("전송 뒤 거부는 목록 조회 명령에만 쓴다: $command")
        }
    }

    private fun listingStream(command: String, lines: () -> List<String>): InputStream? {
        val behavior = serverBehaviors[command]
        if (behavior is ServerBehavior.RefuseAfterData) {
            sentCommands += command
            return startListing(lines(), finalReply = behavior.code to behavior.text)
        }
        return respond(command, refused = { null }) { startListing(lines(), finalReply = 226 to "226 Transfer complete") }
    }

    private fun startListing(lines: List<String>, finalReply: Pair<Int, String>): InputStream {
        reply(150, "150 Here comes the directory listing")
        pendingListingReply = finalReply
        val readFailure = listingReadFailure
        val stream = if (readFailure == null) {
            ByteArrayInputStream(lines.joinToString("") { "$it$listingLineEnd" }.toByteArray(charset(listingEncoding ?: controlEncoding)))
        } else {
            object : InputStream() {
                override fun read(): Int = throw readFailure
                override fun read(b: ByteArray, off: Int, len: Int): Int = throw readFailure
            }
        }
        return stream.also { lastListingStream = it }
    }

    private fun unixListLine(mode: String, size: Int, name: String): String = "$mode 1 user group $size Jan  1 00:00 $name"

    private fun <T> refuseStream(): T? {
        reply(streamRefusal.code, streamRefusal.text)
        return null
    }

    private fun completed(code: Int, text: String): Boolean {
        reply(code, text)
        return true
    }

    private fun reply(code: Int, text: String) {
        lastReplyCode = code
        lastReplyString = text
        fireReplyReceived(code, text)
    }

    private companion object {
        const val SYSTEM_TYPE = "UNIX Type: L8"
        const val DIRECTORY_MODE = "drwxr-xr-x"
        const val FILE_MODE = "-rw-r--r--"
    }
}
