package com.todokanai.composepracticenew.datasource

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** 로컬 트리 순회([localTreeTopDown], [localTreeBottomUp])의 순서와 항목 종류([entryKind])를 검증하는 단위 테스트. */
class LocalTreeTest {

    private val root: File = Files.createTempDirectory("local-tree-test").toFile().apply {
        File(this, "sub").mkdirs()
        File(this, "sub/a.txt").writeText("A")
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun `위에서 아래로 훑으면 폴더가 그 하위 항목보다 먼저 온다`() {
        assertEquals(listOf("", "sub", "sub/a.txt"), root.localTreeTopDown().map { root.slashRelativePathOf(it.file) }.toList())
    }

    @Test
    fun `아래에서 위로 훑으면 하위 항목이 그 폴더보다 먼저 온다`() {
        assertEquals(listOf("sub/a.txt", "sub", ""), root.localTreeBottomUp().map { root.slashRelativePathOf(it.file) }.toList())
    }

    @Test
    fun `없는 항목의 종류는 파일이다`() {
        assertEquals(LocalEntryKind.FILE, File(root, "missing").entryKind)
    }
}
