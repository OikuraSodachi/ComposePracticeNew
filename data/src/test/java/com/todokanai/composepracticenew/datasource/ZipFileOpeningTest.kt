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
import java.io.FileNotFoundException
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
        outside.writeBytes(outside.readBytes().also { it[it.size - LISTING_OFFSET_HIGH_BYTE_FROM_END] = 0x7F })
        assertUnreadable(outside)
    }

    @Test
    fun `목록 자리가 음수가 되는 ZIP은 입출력 실패가 아니라 읽지 못하는 압축 파일로 실패한다`() {
        assertUnreadable(zipWithOnlyEndRecord(File(dir, "a.zip"), entryCount = 1))

        val negative = zipWithZip64EndRecordSize(File(dir, "b.zip"), recordSize = 44)
        negative.writeBytes(negative.readBytes().also { it[it.size - LISTING_OFFSET_HIGH_BYTE_FROM_END] = 0x80.toByte() })
        assertUnreadable(negative)
    }

    @Test
    fun `목록 자리가 전체 조각 밖인 분할 압축은 입출력 실패가 아니라 읽지 못하는 압축 파일로 실패한다`() {
        val names = List(20) { "$it.txt" }

        listOf(0, 20).forEach { count ->
            val whole = zipWithEndRecordCount(File(dir, "whole.tmp"), names, count).readBytes()
            assertUnreadable(numberedZipOf("a", withListingOffset(whole, offset = 0x7F000000)))
        }
    }

    @Test
    fun `ZIP64 끝 레코드의 자리가 파일 끝을 넘으면 그 자리로 옮기기 전에 실패한다`() {
        val outside = zipWithZip64EndRecordSize(File(dir, "a.zip"), recordSize = 44)
        outside.writeBytes(outside.readBytes().also { it[it.size - LOCATOR_OFFSET_HIGH_BYTE_FROM_END] = 0x7F })

        val thrown = assertThrows(LocalFailureException::class.java) { openZipFile(outside) }

        assertEquals(FailureReason.UnreadableArchive("a.zip"), thrown.reason)
        assertEquals(ZipException::class.java, thrown.cause?.javaClass)
    }

    @Test
    fun `마지막 조각에서 끝 레코드 앞에 20바이트가 없는 분할 압축은 읽지 못하는 압축 파일로 실패한다`() {
        openZipFile(zipSplitInTwo("ok", lastPartBytes = END_RECORD_BYTES + 20)).use { assertEquals("a.txt", it.fileHeaders.single().fileName) }

        listOf(END_RECORD_BYTES + 19, END_RECORD_BYTES, END_RECORD_BYTES - 1).forEach { assertUnreadable(zipSplitInTwo("a", lastPartBytes = it)) }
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
        val first = File(dir, "a.zip.001").apply { writeText("first part") }
        File(dir, "a.zip.002").mkdir()

        assertThrows(FileNotFoundException::class.java) { openZipFile(first) }
    }

    @Test
    fun `ZIP64 없이 항목이 65536개 이상이면 일부만 읽지 않고 읽지 못하는 압축 파일로 실패한다`() {
        listOf(65536, 65537).forEach { count -> assertUnreadable(zipWithWrappedEntryCount(File(dir, "a.zip"), count)) }
    }

    @Test
    fun `끝 레코드가 적은 항목 수보다 목록이 길면 읽지 못하는 압축 파일로 실패한다`() {
        val names = listOf("a.txt", "b.txt", "c.txt")
        openZipFile(zipWithEndRecordCount(File(dir, "ok.zip"), names, count = 3)).use { zf -> assertEquals(names, zf.fileHeaders.map { it.fileName }) }

        listOf(0, 1, 2).forEach { count -> assertUnreadable(zipWithEndRecordCount(File(dir, "a.zip"), names, count)) }
    }

    @Test
    fun `이어 붙인 분할 압축도 목록을 다 읽지 못하면 실패한다`() {
        val names = List(20) { "$it.txt" }
        val whole = { count: Int -> zipWithEndRecordCount(File(dir, "whole.tmp"), names, count).readBytes() }
        openZipFile(numberedZipOf("ok", whole(20))).use { assertEquals(20, it.fileHeaders.size) }

        listOf(0, 19).forEach { count -> assertUnreadable(numberedZipOf("a", whole(count))) }
    }

    @Test
    fun `같은 기록이 목록에 두 번 든 ZIP은 읽지 못하는 압축 파일로 알린다`() {
        assertUnreadable(zipWithRepeatedLastRecord(File(dir, "a.zip")))
    }

    @Test
    fun `ZIP64는 ZIP64 끝 레코드의 목록 크기로 다 읽었는지 판정한다`() {
        val names = listOf("a.txt", "b.txt", "c.txt")
        openZipFile(zipWithZip64EntryCount(File(dir, "ok.zip"), names, count = 3)).use { zf -> assertEquals(names, zf.fileHeaders.map { it.fileName }) }

        listOf(0, 2).forEach { count -> assertUnreadable(zipWithZip64EntryCount(File(dir, "a.zip"), names, count)) }
    }

    @Test
    fun `목록 뒤에 디지털 서명이 있는 ZIP은 열리고 다른 것이 있으면 실패한다`() {
        val signature = byteArrayOf(0x50, 0x4B, 0x05, 0x05, 0x03, 0x00, 1, 2, 3)
        openZipFile(zipWithBytesAfterListing(File(dir, "ok.zip"), signature)).use { assertEquals("a.txt", it.fileHeaders.single().fileName) }

        assertUnreadable(zipWithBytesAfterListing(File(dir, "a.zip"), signature + 0))
        assertUnreadable(zipWithBytesAfterListing(File(dir, "a.zip"), ByteArray(9)))
    }

    private fun zipSplitInTwo(name: String, lastPartBytes: Int): File {
        val whole = zipWithEndRecordCount(File(dir, "whole.tmp"), listOf("a.txt"), count = 1).readBytes()
        File(dir, "$name.zip.002").writeBytes(whole.copyOfRange(whole.size - lastPartBytes, whole.size))
        return File(dir, "$name.zip.001").apply { writeBytes(whole.copyOfRange(0, whole.size - lastPartBytes)) }
    }

    private fun numberedZipOf(name: String, bytes: ByteArray): File {
        bytes.toList().chunked(bytes.size / 3 + 1).forEachIndexed { i, part -> File(dir, "$name.zip.00${i + 1}").writeBytes(part.toByteArray()) }
        return File(dir, "$name.zip.001")
    }

    private fun assertUnreadable(zip: File) {
        val thrown = assertThrows(LocalFailureException::class.java) { openZipFile(zip) }
        assertEquals(FailureReason.UnreadableArchive(zip.name), thrown.reason)
    }

    private companion object {
        const val DEFLATE64: Byte = 9
        const val LISTING_OFFSET_HIGH_BYTE_FROM_END = END_RECORD_BYTES + ZIP64_LOCATOR_BYTES + 1
        const val LOCATOR_OFFSET_HIGH_BYTE_FROM_END = END_RECORD_BYTES + 5
    }
}
