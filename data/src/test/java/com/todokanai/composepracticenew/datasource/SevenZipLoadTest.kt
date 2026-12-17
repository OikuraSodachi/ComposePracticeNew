package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import net.sf.sevenzipjbinding.SevenZipNativeInitializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SevenZipLoadTest {

    @Test
    fun `라이브러리를 불러오지 못하면 압축 라이브러리를 쓸 수 없음으로 실패한다`() {
        val thrown = assertThrows(LocalFailureException::class.java) {
            loadSevenZip { throw SevenZipNativeInitializationException("no native library") }
        }

        assertEquals(FailureReason.ArchiveLibraryUnavailable, thrown.reason)
    }
}
