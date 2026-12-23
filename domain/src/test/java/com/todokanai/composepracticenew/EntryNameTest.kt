package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.EntryName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryNameTest {

    @Test
    fun `공통 규칙을 지킨 이름은 그대로 담는다`() {
        listOf("a.txt", "new folder", ".hidden", "가나다").forEach { assertEquals(it, EntryName.of(it)?.value) }
    }

    @Test
    fun `공통 규칙을 어긴 이름으로는 만들 수 없다`() {
        listOf("", " ", " a", "a ", "a/b", "a\\b", "..", ".", "a\nb").forEach { assertNull("name=\"$it\"", EntryName.of(it)) }
    }
}
