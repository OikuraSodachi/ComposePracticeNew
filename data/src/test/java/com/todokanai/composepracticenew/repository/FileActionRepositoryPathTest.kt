package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.LocalArchiveCompression
import com.todokanai.composepracticenew.datasource.LocalArchiveExtraction
import com.todokanai.composepracticenew.datasource.LocalEntryMutator
import com.todokanai.composepracticenew.datasource.LocalTreeTransfer
import com.todokanai.composepracticenew.datasource.ZipArchiveCompressor
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FileActionRepositoryPathTest {

    private val dir: File = Files.createTempDirectory("file-action-path-test").toFile()
    private val repo = FileActionRepositoryImpl(
        LocalTreeTransfer(UnexpectedLeftoverDiscarder, Dispatchers.IO),
        LocalArchiveCompression(mapOf(ArchiveFormat.ZIP to ZipArchiveCompressor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO),
        LocalArchiveExtraction(emptySet(), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO),
        LocalEntryMutator(Dispatchers.IO)
    )

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `압축 파일은 부모 디렉터리 아래 받은 이름에 형식의 확장자를 붙여 만든다`() {
        val source = File(dir, "a.txt").apply { writeText("data") }

        assertEquals(IoResult.Done, runBlocking { repo.compressAction(setOf(source.path), dir.path, EntryName.of("out")!!, ArchiveFormat.ZIP, password = null) {} })

        assertTrue(File(dir, "out.zip").isFile)
    }
}
