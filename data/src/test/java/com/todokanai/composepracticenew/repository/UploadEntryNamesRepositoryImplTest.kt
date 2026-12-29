package com.todokanai.composepracticenew.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UploadEntryNamesRepositoryImplTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `폴더마다 바로 안 항목 이름을 올리는 폴더 이름부터 이은 표시용 경로와 함께 돌려주고 파일 경로는 건너뛴다(#323)`() = runTest {
        val root = temp.newFolder("photos")
        root.resolve("sub/deeper").mkdirs()
        root.resolve("x.jpg").writeText("x")
        root.resolve("sub/y.jpg").writeText("y")
        val file = temp.newFile("alone.txt")

        val result = UploadEntryNamesRepositoryImpl(Dispatchers.IO).folderEntryNames(listOf(root.absolutePath, file.absolutePath))

        assertEquals(
            mapOf("photos" to setOf("sub", "x.jpg"), "photos/sub" to setOf("deeper", "y.jpg")),
            result.associate { it.folderLabel to it.names.toSet() },
        )
    }

    @Test
    fun `위 폴더부터 돌려준다`() = runTest {
        val root = temp.newFolder("photos")
        root.resolve("sub/deeper").mkdirs()
        root.resolve("sub/deeper/z.txt").writeText("z")
        root.resolve("x.jpg").writeText("x")

        val result = UploadEntryNamesRepositoryImpl(Dispatchers.IO).folderEntryNames(listOf(root.absolutePath))

        assertEquals(listOf("photos", "photos/sub", "photos/sub/deeper"), result.map { it.folderLabel })
    }
}
