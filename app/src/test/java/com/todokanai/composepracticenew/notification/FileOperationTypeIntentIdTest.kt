package com.todokanai.composepracticenew.notification

import com.todokanai.composepracticenew.model.FileOperationType
import org.junit.Assert.assertEquals
import org.junit.Test

class FileOperationTypeIntentIdTest {

    @Test
    fun `작업 종류마다 id가 다르다`() {
        val ids = FileOperationType.entries.map { it.intentId }

        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `id로 작업 종류를 되찾고 모르는 id면 없다고 답한다`() {
        FileOperationType.entries.forEach { assertEquals(it, fileOperationTypeOf(it.intentId)) }
        assertEquals(null, fileOperationTypeOf(0))
    }
}
