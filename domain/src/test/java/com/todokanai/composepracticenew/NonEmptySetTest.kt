package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.toNonEmptySetOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NonEmptySetTest {

    @Test
    fun `빈 집합으로는 만들 수 없다`() {
        assertNull(emptySet<String>().toNonEmptySetOrNull())
    }

    @Test
    fun `원래 집합의 순서를 유지한다`() {
        assertEquals(listOf("b", "a", "c"), linkedSetOf("b", "a", "c").toNonEmptySetOrNull()?.toList())
    }

    @Test
    fun `만든 뒤 원래 집합을 비워도 비지 않는다`() {
        val source = mutableSetOf("a")
        val copied = source.toNonEmptySetOrNull()

        source.clear()

        assertEquals(setOf("a"), copied)
    }

    @Test
    fun `원소가 같은 다른 집합과 같다`() {
        val set = setOf("a", "b").toNonEmptySetOrNull()

        assertEquals(setOf("b", "a"), set)
        assertEquals(set, setOf("b", "a"))
        assertEquals(setOf("b", "a").hashCode(), set.hashCode())
    }
}
