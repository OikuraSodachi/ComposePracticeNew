package com.todokanai.composepracticenew.data.ftp

import org.apache.commons.net.ftp.FTPCmd
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal interface FtpCommandClient {

    val workingDirectory: String?

    val homeDirectory: String?

    val lastSentCommand: String?

    fun changeDirectory(pathname: String): Boolean

    fun hasFeature(feature: FTPCmd): Boolean

    fun getSystemType(): String

    fun getControlEncoding(): String

    fun getReplyCode(): Int

    fun getReplyString(): String

    fun getReplyStrings(): Array<String>

    fun openListStream(): InputStream?

    fun openMlsdStream(pathname: String): InputStream?

    fun retrieveFileStream(remote: String): InputStream?

    fun storeFileStream(remote: String): OutputStream?

    fun completePendingCommand(): Boolean

    fun sendMlst(pathname: String): Int

    fun sendNoOp(): Boolean

    fun rename(from: String, to: String): Boolean

    fun deleteFile(pathname: String): Boolean

    fun removeDirectory(pathname: String): Boolean

    fun makeDirectory(pathname: String): Boolean
}
