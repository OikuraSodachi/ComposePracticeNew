package com.todokanai.composepracticenew.data.ftp

import org.apache.commons.net.ftp.FTPFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 목록 줄 하나를 읽는 규칙([FtpListingFormat.mlsdFacts], [FtpListingFormat.isDecodedName])을 검증하는 단위 테스트. */
class FtpListingFormatTest {

    @Test
    fun `원본 줄이 없는 항목은 사실이 없다`() {
        assertEquals(emptyMap<String, String>(), FtpListingFormat.mlsdFacts(FTPFile()))
    }

    @Test
    fun `이름에 U+FFFD가 있으면 읽지 못한 이름으로 본다`() {
        assertFalse(FtpListingFormat.isDecodedName("a�.txt"))
        assertTrue(FtpListingFormat.isDecodedName("가.txt"))
    }
}
