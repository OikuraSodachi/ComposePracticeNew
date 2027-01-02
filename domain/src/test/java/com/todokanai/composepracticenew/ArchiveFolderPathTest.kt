package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchiveFolderPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveFolderPathTest {

    private fun path(vararg names: String) = ArchiveFolderPath(names.toList())

    @Test
    fun `이름이 없는 위치만 루트다`() {
        assertTrue(ArchiveFolderPath.ROOT.isRoot)
        assertEquals(path(), ArchiveFolderPath.ROOT)
        assertFalse(path("a").isRoot)
    }

    @Test
    fun `하위 폴더의 위치는 이름을 끝에 더한 것이다`() {
        assertEquals(path("a"), ArchiveFolderPath.ROOT.child("a"))
        assertEquals(path("a", "b"), path("a").child("b"))
    }

    @Test
    fun `자신과 그 아래 폴더는 안쪽이다`() {
        assertTrue(path("a").isSameOrInside(path("a")))
        assertTrue(path("a", "b", "c").isSameOrInside(path("a")))
        assertTrue(path("a").isSameOrInside(ArchiveFolderPath.ROOT))
    }

    @Test
    fun `상위 폴더와 이름 앞부분만 같은 폴더는 안쪽이 아니다`() {
        assertFalse(path("a").isSameOrInside(path("a", "b")))
        assertFalse(path("ab").isSameOrInside(path("a")))
        assertFalse(path("b", "a").isSameOrInside(path("a")))
    }
}
