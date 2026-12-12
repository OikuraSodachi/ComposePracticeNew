package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** [ArchiveSize]가 서로 맞지 않는 크기 정보를 받지 않는지, 항목 크기의 합([knownBytesSumOf])이 넘치면 실패로 알리는지 검증하는 단위 테스트. */
class ArchiveSizeTest {

    @Test
    fun `모순된 크기 정보는 만들 때 거부한다`() {
        assertThrows(IllegalArgumentException::class.java) { ArchiveSize(knownBytes = -1, fileCount = 1, unknownSizeCount = 0) }
        assertThrows(IllegalArgumentException::class.java) { ArchiveSize(knownBytes = 0, fileCount = 1, unknownSizeCount = 2) }
    }

    @Test
    fun `항목 크기의 합이 Long을 넘으면 읽지 못하는 아카이브로 알린다`() {
        val failure = assertThrows(LocalFailureException::class.java) { knownBytesSumOf(listOf(Long.MAX_VALUE, 1L), "a.zip") }

        assertEquals(FailureReason.UnreadableArchive("a.zip"), failure.reason)
    }

    @Test
    fun `항목 크기의 합을 구한다`() {
        assertEquals(6L, knownBytesSumOf(listOf(1L, 2L, 3L), "a.zip"))
    }
}
