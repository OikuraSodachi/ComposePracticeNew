package com.todokanai.composepracticenew.data.ftp

import org.apache.commons.net.ftp.FTPCmd
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * 연결 수명(로그인·종료)과 기록 없는 디렉터리 이동을 FTPClient 원본처럼 부를 수 없게, 명령 블록에는 이 타입만 넘긴다. 함수 이름은 구현([SessionFtpClient])이 commons-net에서 물려받는 함수와 같다.
 */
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

    /** 임의 명령을 보내는 함수는 두지 않는다 — CWD를 보내면 [workingDirectory]가 서버와 어긋난다. */
    fun sendMlst(pathname: String): Int

    fun sendNoOp(): Boolean

    fun rename(from: String, to: String): Boolean

    fun deleteFile(pathname: String): Boolean

    fun removeDirectory(pathname: String): Boolean

    fun makeDirectory(pathname: String): Boolean
}
