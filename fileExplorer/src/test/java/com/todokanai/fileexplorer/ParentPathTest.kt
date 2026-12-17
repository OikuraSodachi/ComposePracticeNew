package com.todokanai.fileexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParentPathTest {

    @Test
    fun `마지막 구분자 앞의 경로를 돌려준다`() {
        assertEquals("/a/b", defaultParentPath("/a/b/c"))
        assertEquals("ftp://host/a", defaultParentPath("ftp://host/a/b"))
    }

    @Test
    fun `구분자 앞이 비면 null을 돌려준다`() {
        assertNull(defaultParentPath("/"))
        assertNull(defaultParentPath("/a"))
    }

    @Test
    fun `구분자가 없으면 null을 돌려준다`() {
        assertNull(defaultParentPath("a"))
    }
}
