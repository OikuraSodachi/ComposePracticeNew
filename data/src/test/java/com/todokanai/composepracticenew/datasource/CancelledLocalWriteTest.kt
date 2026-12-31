package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ArchiveFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.sf.sevenzipjbinding.ExtractAskMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CancelledLocalWriteTest {

    private val dir: File = Files.createTempDirectory("cancelled-local-write-test").toFile()
    private val a = File(dir, "a.txt").apply { writeText("AAAA") }
    private val b = File(dir, "b.txt").apply { writeText("BBBB") }
    private val out = File(dir, "out").apply { mkdirs() }

    private val cancelOnB = ProgressListener { if ((it as? ProgressPhase.Bytes)?.currentFile?.name == "b.txt") throw CancellationException("취소") }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `복사를 취소하면 쓰던 파일만 지우고 이미 복사한 파일은 남긴다`() {
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        assertThrows(CancellationException::class.java) { runBlocking { transfer.copy(linkedSetOf(a.path, b.path), out.path, UnexpectedConflictResolver, cancelOnB) } }

        assertEquals("AAAA", File(out, "a.txt").readText())
        assertFalse(File(out, "b.txt").exists())
    }

    @Test
    fun `압축을 취소하면 만들던 압축 파일을 지운다`() {
        val compression = LocalArchiveCompression(mapOf(ArchiveFormat.ZIP to ZipArchiveCompressor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO)

        assertThrows(CancellationException::class.java) {
            runBlocking { compression.compress(linkedSetOf(a.path, b.path), out.path, "archive", ArchiveFormat.ZIP, null, cancelOnB) }
        }

        assertFalse(File(out, "archive.zip").exists())
    }

    @Test
    fun `압축을 다 쓴 직후의 완료 보고에서 취소돼도 압축 파일을 지운다`() {
        val compression = LocalArchiveCompression(mapOf(ArchiveFormat.ZIP to ZipArchiveCompressor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO)

        assertThrows(CancellationException::class.java) {
            runBlocking {
                compression.compress(linkedSetOf(a.path, b.path), out.path, "archive", ArchiveFormat.ZIP, password = null) {
                    if (it is ProgressPhase.Bytes && (it.amount as? ByteAmount.Known)?.percent == 100) throw CancellationException("취소")
                }
            }
        }

        assertFalse(File(out, "archive.zip").exists())
    }

    @Test
    fun `ZIP 해제를 취소하면 쓰던 항목만 지우고 이미 푼 항목은 남긴다`() {
        val zip = File(dir, "src.zip")
        ZipOutputStream(zip.outputStream()).use { zos ->
            listOf(a, b).forEach { file ->
                zos.putNextEntry(ZipEntry(file.name))
                zos.write(file.readBytes())
                zos.closeEntry()
            }
        }

        assertThrows(CancellationException::class.java) {
            val tracker = ByteProgressTracker(8, 2, cancelOnB)
            ZipArchiveExtractor().extract(zip.path, ArchiveEntryWriter(ExtractionRoot(out), UnexpectedConflictAsk, tracker, UnexpectedLeftoverDiscarder, {}), unexpectedPasswordSession(), tracker, ExtractionScope.Whole)
        }

        assertEquals("AAAA", File(out, "a.txt").readText())
        assertFalse(File(out, "b.txt").exists())
    }

    @Test
    fun `RAR 해제를 취소하면 닫을 때 쓰던 항목을 지운다`() {
        val tracker = ByteProgressTracker(4, 1, cancelOnB)
        val callback = SevenZipExtractCallback({ SevenZipEntryKind.File("b.txt") }, { "b.txt" }, { 4L }, { null }, ArchiveEntryWriter(ExtractionRoot(out), UnexpectedConflictAsk, tracker, UnexpectedLeftoverDiscarder, {}), tracker)

        val stream = callback.getStream(0, ExtractAskMode.EXTRACT)!!
        assertThrows(CancellationException::class.java) { stream.write("BB".toByteArray()) }
        callback.close()

        assertFalse(File(out, "b.txt").exists())
    }
}
