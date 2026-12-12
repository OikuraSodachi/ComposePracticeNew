package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.IoResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** [LocalFileDataSource.listFiles]가 읽지 못한 디렉터리를 빈 폴더로 바꾸지 않고 실패 결과로 알리는지 검증하는 단위 테스트(#215). */
class LocalFileDataSourceListFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val dataSource = LocalFileDataSource()

    @Test
    fun `빈 디렉터리는 빈 목록이다`() {
        val dir = temp.newFolder("empty")

        assertEquals(IoResult.Success(emptyList<Any>()), dataSource.listFiles(dir.absolutePath))
    }

    @Test
    fun `디렉터리 항목을 반환한다`() {
        val dir = temp.newFolder("d")
        dir.resolve("a.txt").writeText("a")

        assertEquals(listOf("a.txt"), (dataSource.listFiles(dir.absolutePath) as IoResult.Success).value.map { it.name })
    }

    @Test
    fun `파일은 실제 크기를, 디렉터리는 크기 없음을 담는다`() {
        val dir = temp.newFolder("d")
        dir.resolve("a.bin").writeBytes(ByteArray(3))
        dir.resolve("sub").mkdirs()

        val sizes = (dataSource.listFiles(dir.absolutePath) as IoResult.Success).value.associate { it.name to it.size }

        assertEquals(mapOf("a.bin" to 3L, "sub" to null), sizes)
    }

    @Test
    fun `없는 경로는 빈 목록 대신 실패다`() {
        val missing = temp.root.resolve("missing")

        assertTrue(dataSource.listFiles(missing.absolutePath) is IoResult.ItemFailed)
    }

    @Test
    fun `디렉터리가 아닌 경로는 빈 목록 대신 실패다`() {
        val file = temp.newFile("f.txt")

        assertTrue(dataSource.listFiles(file.absolutePath) is IoResult.ItemFailed)
    }

    @Test
    fun `읽을 수 없는 디렉터리는 빈 목록 대신 실패다`() {
        val locked = temp.newFolder("locked").apply { resolve("a.txt").writeText("a") }
        assumeUnlistable(locked)
        try {
            assertTrue(dataSource.listFiles(locked.absolutePath) is IoResult.ItemFailed)
        } finally {
            restoreListable(locked)
        }
    }

    @Test
    fun `끊긴 링크는 목록에서 빠지지 않고 크기와 수정 시각 없는 파일로 남는다`() {
        val d = temp.newFolder("d")
        assumeSymlink(d.resolve("broken"), d.resolve("gone"))

        val entry = (dataSource.listFiles(d.absolutePath) as IoResult.Success).value.single()

        assertFalse(entry.isDirectory)
        assertNull(entry.size)
        assertEquals(0L, entry.lastModifiedMillis)
    }
}
