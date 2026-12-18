package com.todokanai.composepracticenew.data.room

import org.junit.Assert.assertEquals
import org.junit.Test

class StoredProtocolTest {

    @Test
    fun `FTP 기본값 상수는 Room이 저장하는 FTP 상수 이름과 같다`() {
        assertEquals(StoredProtocol.FTP.name, PROTOCOL_FTP)
    }
}
