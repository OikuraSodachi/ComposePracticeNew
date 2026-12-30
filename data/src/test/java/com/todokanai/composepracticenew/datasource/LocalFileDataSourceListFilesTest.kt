package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalFileDataSourceListFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val dataSource = LocalFileDataSource(Dispatchers.IO)

    @Test
    fun `빈 디렉터리는 빈 목록이다`() {
        val dir = temp.newFolder("empty")

        assertEquals(IoResult.Success(emptyList<Any>()), runBlocking { dataSource.listFiles(dir.absolutePath) })
    }

    @Test
    fun `디렉터리 항목을 반환한다`() {
        val dir = temp.newFolder("d")
        dir.resolve("a.txt").writeText("a")

        assertEquals(listOf("a.txt"), (runBlocking { dataSource.listFiles(dir.absolutePath) } as IoResult.Success).value.map { it.name })
    }

    @Test
    fun `파일은 실제 크기를, 디렉터리는 크기 없음을 담는다`() {
        val dir = temp.newFolder("d")
        dir.resolve("a.bin").writeBytes(ByteArray(3))
        dir.resolve("sub").mkdirs()

        val sizes = (runBlocking { dataSource.listFiles(dir.absolutePath) } as IoResult.Success).value.associate { it.name to it.size }

        assertEquals(mapOf("a.bin" to 3L, "sub" to null), sizes)
    }

    @Test
    fun `없는 경로는 빈 목록 대신 없음을 알리는 실패다`() {
        val missing = temp.root.resolve("missing")

        assertEquals(notListed(ListingRefusal.NOT_FOUND), runBlocking { dataSource.listFiles(missing.absolutePath) })
    }

    @Test
    fun `디렉터리가 아닌 경로는 빈 목록 대신 폴더가 아님을 알리는 실패다`() {
        val file = temp.newFile("f.txt")

        assertEquals(notListed(ListingRefusal.NOT_FOLDER), runBlocking { dataSource.listFiles(file.absolutePath) })
    }

    @Test
    fun `읽을 수 없는 디렉터리는 빈 목록 대신 권한 없음을 알리는 실패다`() {
        val locked = temp.newFolder("locked").apply { resolve("a.txt").writeText("a") }
        assumeUnlistable(locked)
        try {
            assertEquals(notListed(ListingRefusal.ACCESS_DENIED), runBlocking { dataSource.listFiles(locked.absolutePath) })
        } finally {
            restoreListable(locked)
        }
    }

    @Test
    fun `끊긴 링크는 목록에서 빠지지 않고 크기와 수정 시각 없는 파일로 남는다`() {
        val d = temp.newFolder("d")
        assumeSymlink(d.resolve("broken"), d.resolve("gone"))

        val entry = (runBlocking { dataSource.listFiles(d.absolutePath) } as IoResult.Success).value.single()

        assertFalse(entry.isDirectory)
        assertNull(entry.size)
        assertEquals(0L, entry.lastModifiedMillis)
    }

    private fun notListed(kind: ListingRefusal) = IoResult.ItemFailed(FailureReason.FolderNotListed(kind))
}
