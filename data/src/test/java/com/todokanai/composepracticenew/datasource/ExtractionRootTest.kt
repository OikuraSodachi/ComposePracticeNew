package com.todokanai.composepracticenew.datasource

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ExtractionRootTest {

    private val dir: File = Files.createTempDirectory("extraction-root-test").toFile()
    private val dest: File = File(dir, "dest").apply { mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `루트를 정규 경로가 아닌 형태로 받아도 정규 경로의 위치를 돌려준다`() {
        val root = ExtractionRoot(File(dir, "dest/../dest"))

        assertEquals(File(dest.canonicalFile, "a/b.txt").canonicalFile, root.targetOf("a/b.txt"))
    }

    @Test
    fun `루트 밖을 가리키는 항목은 풀지 않는다`() {
        val root = ExtractionRoot(dest)

        assertNull(root.targetOf("../evil.txt"))
    }

    @Test
    fun `루트 자신을 가리키는 항목은 풀지 않는다`() {
        assertNull(ExtractionRoot(dest).targetOf("a/.."))
    }

    @Test
    fun `루트 위로 나갔다 루트 이름으로 다시 들어오는 항목도 풀지 않는다`() {
        val root = ExtractionRoot(dest)

        assertNull(root.targetOf("../dest/x.txt"))
        assertNull(root.targetOf("a/../../dest/x.txt"))
    }

    @Test
    fun `절대 경로 항목은 루트 안을 가리켜도 풀지 않는다`() {
        assertNull(extractionSegmentsOf("/storage/emulated/0/Download/dest/x.txt"))
    }

    @Test
    fun `이름에 NUL이 든 항목은 풀지 않는다`() {
        assertNull(ExtractionRoot(dest).targetOf("a\u0000b.txt"))
        assertNull(ExtractionRoot(dest).targetOf("d\u0000/x.txt"))
    }

    @Test
    fun `루트 위로 올라가지 않는 점 세그먼트는 정리해 푼다`() {
        assertEquals(File(dest.canonicalFile, "b/x.txt"), ExtractionRoot(dest).targetOf("./a/../b//x.txt"))
    }

}
