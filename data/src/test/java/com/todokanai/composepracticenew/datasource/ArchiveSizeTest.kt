package com.todokanai.composepracticenew.datasource

import org.junit.Assert.assertThrows
import org.junit.Test

/** [ArchiveSize]가 서로 맞지 않는 크기 정보를 받지 않는지 검증하는 단위 테스트. */
class ArchiveSizeTest {

    @Test
    fun `모순된 크기 정보는 만들 때 거부한다`() {
        assertThrows(IllegalArgumentException::class.java) { ArchiveSize(knownBytes = -1, fileCount = 1, unknownSizeCount = 0) }
        assertThrows(IllegalArgumentException::class.java) { ArchiveSize(knownBytes = 0, fileCount = 1, unknownSizeCount = 2) }
    }
}
