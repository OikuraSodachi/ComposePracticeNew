package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.CompressionMethod
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.random.Random

class SplitZipExtractionTest {

    private val dir: File = Files.createTempDirectory("split-zip-test").toFile()
    private val dest: File = File(dir, "dest").apply { mkdirs() }
    private val content: ByteArray = Random(1).nextBytes(SPLIT_SIZE * 3 + 1000)
    private val extraction = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `PKWARE 분할 ZIP은 zip 파일로 열어 아카이브 이름의 폴더에 푼다`() {
        val zip = pkwareSplitZip()

        val result = unzip(zip)

        assertEquals(IoResult.Done, result)
        assertArrayEquals(content, File(dest, "a/big.bin").readBytes())
    }

    @Test
    fun `PKWARE 분할 ZIP의 볼륨을 함께 받아도 한 번만 푼다`() {
        val zip = pkwareSplitZip()
        val volumes = dir.listFiles()!!.filter { it.isFile }.map { it.path }

        val result = runBlocking { extraction.unzip(extraction.extractionTargetOf(volumes.toSet())!!, dest.path, ExtractLayout.IntoArchiveFolder, UnexpectedConflictResolver, UnexpectedPasswordProvider) {} }

        assertTrue(volumes.toString(), volumes.size > 2)
        assertEquals(IoResult.Done, result)
        assertArrayEquals(content, File(dest, "a/big.bin").readBytes())
        assertEquals(listOf("a"), dest.list()!!.toList())
        assertEquals(zip.path, extraction.extractionTargetOf(volumes.toSet()))
    }

    @Test
    fun `PKWARE 분할 ZIP의 볼륨이 빠지면 아무것도 풀지 않고 빠진 볼륨을 알린다`() {
        val zip = pkwareSplitZip()
        File(dir, "a.z02").delete()

        val result = unzip(zip)

        assertEquals(IoResult.ItemFailed(FailureReason.MissingArchiveVolume("a.zip", "a.z02")), result)
        assertFalse(File(dest, "a").exists())
    }

    @Test
    fun `PKWARE 분할 ZIP에 해석하지 못한 이름이 있으면 볼륨이 빠졌어도 이름 실패를 알린다`() {
        val zip = pkwareSplitZip()
        File(dir, "a.z02").delete()
        makeListedNameUndecodable(zip)

        val result = unzip(zip)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryNameUnreadable), result)
        assertFalse(File(dest, "a").exists())
    }

    @Test
    fun `번호 분할 ZIP은 001 볼륨으로 열어 볼륨 번호와 확장자를 뺀 이름의 폴더에 푼다`() {
        val first = numberedSplitZip()

        val result = unzip(first)

        assertEquals(IoResult.Done, result)
        assertArrayEquals(content, File(dest, "a/big.bin").readBytes())
    }

    @Test
    fun `번호 분할 ZIP의 가운데 볼륨이 빠지면 아무것도 풀지 않고 빠진 볼륨을 알린다`() {
        val first = numberedSplitZip()
        File(dir, "a.zip.002").delete()

        val result = unzip(first)

        assertEquals(IoResult.ItemFailed(FailureReason.MissingArchiveVolume("a.zip.001", "a.zip.002")), result)
        assertFalse(File(dest, "a").exists())
    }

    private fun unzip(archive: File): IoResult<Unit> = runBlocking {
        extraction.unzip(archive.path, dest.path, ExtractLayout.IntoArchiveFolder, UnexpectedConflictResolver, UnexpectedPasswordProvider) {}
    }

    private fun pkwareSplitZip(): File {
        val source = sourceFile()
        val zip = File(dir, "a.zip")
        ZipFile(zip).use { it.createSplitZipFile(listOf(source), storeParameters(), true, SPLIT_SIZE.toLong()) }
        source.delete()
        return zip
    }

    private fun makeListedNameUndecodable(zip: File) {
        val bytes = zip.readBytes()
        val nameStart = String(bytes, Charsets.ISO_8859_1).lastIndexOf("big.bin")
        bytes[nameStart] = 0xFF.toByte()
        zip.writeBytes(bytes)
    }

    private fun numberedSplitZip(): File {
        val source = sourceFile()
        val whole = File(dir, "whole.tmp")
        ZipFile(whole).use { it.addFile(source, storeParameters()) }
        whole.readBytes().asList().chunked(SPLIT_SIZE).forEachIndexed { i, chunk ->
            File(dir, "a.zip.%03d".format(i + 1)).writeBytes(chunk.toByteArray())
        }
        whole.delete()
        source.delete()
        return File(dir, "a.zip.001")
    }

    private fun sourceFile(): File = File(Files.createTempDirectory(dir.toPath(), "src").toFile(), "big.bin").apply { writeBytes(content) }

    private fun storeParameters() = ZipParameters().apply { compressionMethod = CompressionMethod.STORE }

    private companion object {
        const val SPLIT_SIZE = 65536
    }
}
