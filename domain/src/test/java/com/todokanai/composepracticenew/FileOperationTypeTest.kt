package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FileOperationType
import org.junit.Assert.assertEquals
import org.junit.Test

class FileOperationTypeTest {

    @Test
    fun `작업 종류마다 id가 다르다`() {
        val ids = FileOperationType.entries.map { it.id }

        assertEquals(ids.size, ids.toSet().size)
    }
}
