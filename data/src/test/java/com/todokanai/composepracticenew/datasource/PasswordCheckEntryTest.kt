package com.todokanai.composepracticenew.datasource

import net.lingala.zip4j.model.FileHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 비밀번호 확인에 쓸 항목을 고르는 기준([passwordCheckEntryOf])을 검증하는 단위 테스트 — ZIP·RAR 추출기가 함께 쓰는 기준이다.
 */
class PasswordCheckEntryTest {

    @Test
    fun `내용이 있는 항목 중 가장 작은 것을 고르고 0바이트 항목은 고르지 않는다`() {
        val sizes = mapOf("empty" to 0L, "big" to 100L, "small" to 3L)

        assertEquals("small", passwordCheckEntryOf(sizes.keys.toList()) { sizes[it] })
    }

    @Test
    fun `크기를 모르는 항목은 크기를 아는 항목보다 뒤이고 0바이트 항목보다는 앞이다`() {
        val sizes = mapOf("empty" to 0L, "unknown" to null, "big" to 100L)

        assertEquals("big", passwordCheckEntryOf(sizes.keys.toList()) { sizes[it] })
        assertEquals("unknown", passwordCheckEntryOf(listOf("empty", "unknown")) { sizes[it] })
    }

    @Test
    fun `모두 0바이트면 0바이트 항목을 고르고 항목이 없으면 null이다`() {
        assertEquals("a", passwordCheckEntryOf(listOf("a", "b")) { 0L })
        assertNull(passwordCheckEntryOf(emptyList<String>()) { 0L })
    }

    @Test
    fun `ZIP은 암호화된 파일 항목만 고르고 폴더·링크·암호화하지 않은 항목은 고르지 않는다`() {
        val folder = header("d/", isDirectory = true, isEncrypted = true, size = 1)
        val link = header("l", isDirectory = false, isEncrypted = true, size = 1, unixMode = SYMLINK_MODE)
        val plain = header("p", isDirectory = false, isEncrypted = false, size = 1)
        val file = header("f", isDirectory = false, isEncrypted = true, size = 5)

        assertEquals(file, zipPasswordCheckEntryOf(listOf(folder, link, plain, file)))
        assertNull(zipPasswordCheckEntryOf(listOf(folder, link, plain)))
    }

    /** 이름·종류·암호화 여부·크기와 외부 속성의 Unix 모드를 정한 ZIP 항목 머리. */
    private fun header(name: String, isDirectory: Boolean, isEncrypted: Boolean, size: Long, unixMode: Int = REGULAR_FILE_MODE) = FileHeader().apply {
        fileName = name
        this.isDirectory = isDirectory
        this.isEncrypted = isEncrypted
        uncompressedSize = size
        externalFileAttributes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(unixMode shl 16).array()
    }

    private companion object {
        /** 권한 0777의 심볼릭 링크 모드(`lrwxrwxrwx`). */
        const val SYMLINK_MODE = 0xA1FF
        /** 권한 0644의 일반 파일 모드. */
        const val REGULAR_FILE_MODE = 0x81A4
    }
}
