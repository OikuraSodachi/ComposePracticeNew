package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.ftp.unconnectedManager
import com.todokanai.composepracticenew.datasource.LocalFileDataSource
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayNameTest {

    private val ftp = FtpFileSystem(unconnectedManager())
    private val local = LocalFileSystem(LocalFileDataSource(Dispatchers.IO), FakeStorageVolumes())

    @Test
    fun `FTP 경로는 마지막 구간을, 서버 루트는 호스트를 이름으로 쓴다`() {
        assertEquals("b", ftp.displayName("ftp://host/a/b"))
        assertEquals("host", ftp.displayName("ftp://host"))
    }

    @Test
    fun `로컬 경로는 마지막 구간을 이름으로 쓴다`() {
        assertEquals("0", local.displayName("/storage/emulated/0"))
    }

    @Test
    fun `이름 구간이 비어 있으면 경로 전체를 이름으로 쓴다`() {
        assertEquals("C:/", local.displayName("C:/"))
    }
}
