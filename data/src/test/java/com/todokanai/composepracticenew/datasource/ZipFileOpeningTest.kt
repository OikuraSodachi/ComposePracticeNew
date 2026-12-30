package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.AccessDeniedException
import java.nio.file.Files

class ZipFileOpeningTest {

    private val dir: File = Files.createTempDirectory("zip-file-opening-test").toFile()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `헤더를 읽다 zip4j가 IOException이 아닌 예외를 던지면 읽지 못하는 압축 파일로 실패한다`() {
        val zip = zipWithShortZip64Field(File(dir, "a.zip"))

        val thrown = assertThrows(LocalFailureException::class.java) { openZipFile(zip) }

        assertEquals(FailureReason.UnreadableArchive("a.zip"), thrown.reason)
        assertTrue(thrown.cause is RuntimeException)
    }

    @Test
    fun `ZIP64 끝 레코드의 크기가 파일보다 크면 읽지 못하는 압축 파일로 실패한다`() {
        openZipFile(zipWithZip64EndRecordSize(File(dir, "ok.zip"), recordSize = 44)).use { assertEquals("a.txt", it.fileHeaders.single().fileName) }

        listOf(0x50000000L, 0x7FFFFFFFL, Long.MAX_VALUE).forEach { size ->
            assertUnreadable(zipWithZip64EndRecordSize(File(dir, "a.zip"), size))
        }
    }

    @Test
    fun `ZIP이 아닌 파일과 목록 자리가 파일 밖인 ZIP은 읽지 못하는 압축 파일로 실패한다`() {
        assertUnreadable(File(dir, "text.zip").apply { writeText("not a zip archive, just text") })

        val outside = zipWithZip64EndRecordSize(File(dir, "a.zip"), recordSize = 44)
        outside.writeBytes(outside.readBytes().also { it[it.size - ZIP64_CENTRAL_OFFSET_FROM_END] = 0x7F })
        assertUnreadable(outside)
    }

    @Test
    fun `읽을 권한이 없는 파일은 손상이 아니라 접근 거부로 실패한다`() {
        val zip = zipWithZip64EndRecordSize(File(dir, "a.zip"), recordSize = 44)
        assumeTrue(zip.setReadable(false) && !zip.canRead())

        assertThrows(AccessDeniedException::class.java) { openZipFile(zip) }
    }

    private fun assertUnreadable(zip: File) {
        val thrown = assertThrows(LocalFailureException::class.java) { openZipFile(zip) }
        assertEquals(FailureReason.UnreadableArchive(zip.name), thrown.reason)
    }

    private companion object {
        const val ZIP64_CENTRAL_OFFSET_FROM_END = 22 + 20 + 7
    }
}
