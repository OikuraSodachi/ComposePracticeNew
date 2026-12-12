package com.todokanai.composepracticenew.datasource

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

/** [replaceFileAtomically]가 대신할 수 없는 자리에서 아무것도 바꾸지 않고 실패하는지 검증하는 단위 테스트. */
class LocalFileReplaceTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `대상이 폴더이면 바꾸지 않고 실패한다`() {
        val src = temp.newFile("src").apply { writeText("S") }
        val target = temp.newFolder("target").apply { resolve("keep.txt").writeText("K") }

        assertThrows(IOException::class.java) { replaceFileAtomically(src, target) }

        assertTrue(target.isDirectory)
        assertEquals("K", target.resolve("keep.txt").readText())
        assertEquals("S", src.readText())
    }
}
