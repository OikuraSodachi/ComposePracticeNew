package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.TransferTotal
import com.todokanai.composepracticenew.model.ProgressPhase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipArchiveExtractorProgressTest {

    private val dir: File = Files.createTempDirectory("zip-extractor-progress-test").toFile()
    private val reports = mutableListOf<ProgressPhase>()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `크기를 아는 항목은 다 쓸 때마다 그 몫을 확정하고 다음 항목에서 되돌리지 않는다`() {
        val zip = zipOf("a.txt" to "aaaa", "b.txt" to "bb")
        val tracker = ByteProgressTracker(TransferTotal.Partial(knownBytes = 6, unknownFileCount = 1), totalFileCount = 3, onProgress = { reports += it })

        ZipArchiveExtractor().extract(zip.path, ArchiveEntryWriter(ExtractionRoot(File(dir, "out")), UnexpectedConflictAsk, tracker, UnexpectedLeftoverDiscarder, {}), unexpectedPasswordSession(), tracker, ExtractionScope.Whole)

        val known = reports.map { it.asPartlyUnknown().knownSize }
        assertEquals(known.map { it.knownWrittenBytes }.sorted(), known.map { it.knownWrittenBytes })
        assertEquals(6L, known.last().knownCompletedBytes)
    }

    private fun zipOf(vararg entries: Pair<String, String>): File =
        File(dir, "test.zip").also { file ->
            ZipOutputStream(file.outputStream()).use { zos ->
                entries.forEach { (name, content) ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray())
                    zos.closeEntry()
                }
            }
        }
}
