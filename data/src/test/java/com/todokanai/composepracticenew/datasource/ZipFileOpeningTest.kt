package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import net.lingala.zip4j.exception.ZipException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.IOException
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

    @Test
    fun `지원하지 않는 압축 방식의 항목이 있으면 손상과 다른 원인으로 실패한다`() {
        val zip = zipWithCompressionMethod(File(dir, "a.zip"), method = DEFLATE64)

        val thrown = assertThrows(LocalFailureException::class.java) { openZipFile(zip) }

        assertEquals(FailureReason.UnsupportedArchiveCompression("a.zip"), thrown.reason)
    }

    @Test
    fun `파일 끝을 넘은 것이 아닌 입출력 실패는 손상으로 바꾸지 않고 그대로 던진다`() {
        val zip = zipWithOnlyEndRecord(File(dir, "a.zip"), entryCount = 1)

        val thrown = assertThrows(ZipException::class.java) { openZipFile(zip) }

        assertEquals(IOException::class.java, thrown.cause?.javaClass)
    }

    private fun assertUnreadable(zip: File) {
        val thrown = assertThrows(LocalFailureException::class.java) { openZipFile(zip) }
        assertEquals(FailureReason.UnreadableArchive(zip.name), thrown.reason)
    }

    private companion object {
        const val DEFLATE64: Byte = 9
        const val ZIP64_CENTRAL_OFFSET_FROM_END = 22 + 20 + 7
    }
}
