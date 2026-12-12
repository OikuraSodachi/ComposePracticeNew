package com.todokanai.composepracticenew.datasource

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.FileHeader
import java.io.IOException
import java.io.InputStream

/** 압축 해제와 추가(비밀번호 확인 항목 고르기)가 같은 기준으로 크기를 모르는 항목을 가르도록 한 곳에 둔다. */
internal fun zipEntrySizeOf(header: FileHeader): Long? = header.uncompressedSize.takeIf { it >= 0 }

/**
 * ZIP 항목이 심볼릭 링크인지 판별한다. ZIP은 링크를 링크 대상 경로를 내용으로 한 파일 항목으로 담고, 링크임은 외부 속성의 Unix 모드로만 알린다.
 * @return 링크 항목이면 true
 */
internal fun isZipLinkEntry(header: FileHeader): Boolean = isZipSymlink(header.externalFileAttributes)

internal fun zipPasswordCheckEntryOf(headers: List<FileHeader>): FileHeader? =
    passwordCheckEntryOf(headers.filter { !it.isDirectory && !isZipLinkEntry(it) && it.isEncrypted }, ::zipEntrySizeOf)

internal fun openZipEntryWith(zf: ZipFile, header: FileHeader, password: String): InputStream? {
    zf.setPassword(password.toCharArray())
    return try {
        zf.getInputStream(header)
    } catch (e: ZipException) {
        if (e.type == ZipException.Type.WRONG_PASSWORD) null else throw e
    }
}

/** 검증값을 통과해 연 뒤 읽다가 난 IOException은 모양과 무관하게 틀렸거나 손상으로 본다 — 틀린 비밀번호로 복호화한 내용은 CRC·HMAC 불일치뿐 아니라 inflate 형식 오류·입력 부족(EOFException)으로도 드러나고, zip4j는 그중 일부를 유형 없는 IOException으로 알려 모양을 나열해서는 빠짐없이 가릴 수 없다. 압축 파일을 읽다 난 기기 오류도 같은 IOException이라 구분하지 못하고 다시 묻는다(질문에서 취소로 끝낸다). */
internal fun checkZipPassword(zf: ZipFile, header: FileHeader, candidate: String, reportChecking: () -> Unit): PasswordCheck {
    val input = openZipEntryWith(zf, header, candidate) ?: return PasswordCheck.WRONG
    return try {
        input.use { drain(it, reportChecking) }
        PasswordCheck.ACCEPTED
    } catch (e: IOException) {
        PasswordCheck.WRONG_OR_DAMAGED
    }
}

/** [input]을 끝까지 읽어 버린다. 버퍼마다 [reportChecking]으로 진행을 보고한다 — 그 보고가 작업 취소를 확인한다. */
private fun drain(input: InputStream, reportChecking: () -> Unit) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (input.read(buffer) != -1) reportChecking()
}
