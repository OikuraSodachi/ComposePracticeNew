package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.OnNameTaken
import java.nio.file.NoSuchFileException
import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.repository.UploadEntryNamesRepositoryImpl
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

class LocalTreeUnlistedFolderTest {

    private val dir: File = Files.createTempDirectory("local-tree-unlisted-test").toFile()
    private val source = File(dir, "src").apply { mkdirs(); File(this, "a.txt").writeText("A") }
    private val locked = File(source, "locked").apply { mkdirs(); File(this, "hidden.txt").writeText("H") }

    @After
    fun tearDown() {
        restoreListable(locked)
        dir.localTreeBottomUp().forEach { it.file.delete() }
    }

    @Test
    fun `순회는 나열하지 못한 폴더를 빈 폴더와 구분해 내놓는다`() {
        val entry = source.localTreeTopDown { throw NoSuchFileException(it.path) }.single()

        assertEquals(source, entry.file)
        assertEquals(FailureReason.FolderNotListed(ListingRefusal.NOT_FOUND), (entry.kind as LocalTreeEntryKind.UnlistedDirectory).reason())
    }

    @Test
    fun `압축은 나열하지 못한 폴더를 빈 폴더로 넣지 않고 나머지로 만든 뒤 실패로 알린다`() = runBlocking {
        assumeUnlistable(locked)
        val compression = LocalArchiveCompression(mapOf(ArchiveFormat.ZIP to ZipArchiveCompressor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO)

        val result = compression.compress(setOf(source.path), dir.path, "out", ArchiveFormat.ZIP, password = null) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("src/locked", FailureReason.FolderNotListed(ListingRefusal.ACCESS_DENIED)))), result)
        ZipFile(File(dir, "out.zip")).use { zip -> assertEquals(listOf("src/", "src/a.txt"), zip.entries().toList().map { it.name }) }
    }

    @Test
    fun `업로드 전 이름 읽기는 업로드가 만들지 않는 나열하지 못한 폴더를 넣지 않는다`() = runBlocking {
        assumeUnlistable(locked)

        val result = UploadEntryNamesRepositoryImpl(Dispatchers.IO).folderEntryNames(listOf(source.path))

        assertEquals(mapOf("src" to listOf("a.txt")), result.associate { it.folderLabel to it.names })
    }

    @Test
    fun `이름 변경의 합치기는 나열하지 못한 폴더를 같은 이름 폴더에 합쳐야 하면 아무것도 옮기지 않고 실패한다`() = runBlocking {
        val dest = File(dir, "dest").apply { mkdirs(); File(this, "locked").mkdirs() }
        assumeUnlistable(locked)

        val result = LocalEntryMutator(Dispatchers.IO).rename(source.path, dest.name, onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(IoResult.ItemFailed(FailureReason.FolderNotListed(ListingRefusal.ACCESS_DENIED, "dest/locked")), result)
        assertEquals("A", File(source, "a.txt").readText())
        assertFalse(File(dest, "a.txt").exists())
    }

    @Test
    fun `이름 변경할 폴더 자신을 나열하지 못하면 같은 이름 폴더에 합치지 않고 그 폴더를 읽지 못한 실패로 알린다`() = runBlocking {
        val dest = File(dir, "dest").apply { mkdirs() }
        assumeUnlistable(source)
        try {
            val result = LocalEntryMutator(Dispatchers.IO).rename(source.path, dest.name, onNameTaken = OnNameTaken.OVERWRITE)

            assertEquals(IoResult.ItemFailed(FailureReason.FolderNotListed(ListingRefusal.ACCESS_DENIED, "dest")), result)
        } finally {
            restoreListable(source)
        }
        assertEquals("A", File(source, "a.txt").readText())
    }

    @Test
    fun `이름 변경의 합치기는 겹치는 폴더가 없는 나열하지 못한 폴더를 안을 읽지 않고 통째로 옮긴다`() = runBlocking {
        val dest = File(dir, "dest").apply { mkdirs() }
        val moved = File(dest, "locked")
        assumeUnlistable(locked)
        try {
            val result = LocalEntryMutator(Dispatchers.IO).rename(source.path, dest.name, onNameTaken = OnNameTaken.OVERWRITE)

            assertEquals(IoResult.Done, result)
            assertFalse(source.exists())
            assertEquals("A", File(dest, "a.txt").readText())
        } finally {
            restoreListable(moved)
        }
        assertEquals("H", File(moved, "hidden.txt").readText())
    }
}
