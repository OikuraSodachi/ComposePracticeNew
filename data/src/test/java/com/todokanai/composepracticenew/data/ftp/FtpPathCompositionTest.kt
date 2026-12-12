package com.todokanai.composepracticenew.data.ftp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FTP 구현이 디렉터리·이름으로 받은 목적지를 ftp:// 경로로 만드는 규칙([FtpUri.child], [FtpUri.sibling])이
 * 목록 항목 경로와 같은 규칙을 따르는지(#228), 서버 주소와 ftp:// 경로를 바꾸는 규칙([FtpUri.of], [ftpServerOf])을 검증하는 단위 테스트(#234).
 */
class FtpPathCompositionTest {

    @Test
    fun `디렉터리 아래 항목 경로를 만든다`() {
        assertEquals("ftp://host/dir/a.txt", FtpUri("ftp://host/dir").child("a.txt").value)
    }

    @Test
    fun `서버 루트 아래 항목 경로를 만든다`() {
        assertEquals("ftp://host/a.txt", FtpUri("ftp://host").child("a.txt").value)
    }

    @Test
    fun `디렉터리 경로가 구분자로 끝나도 목록 항목과 같은 경로를 만든다`() {
        assertEquals("ftp://host/a.txt", FtpUri("ftp://host/").child("a.txt").value)
    }

    @Test
    fun `같은 디렉터리 안의 다른 이름 경로를 만든다`() {
        assertEquals("ftp://host/dir/b.txt", FtpUri("ftp://host/dir/a.txt").sibling("b.txt").value)
        assertEquals("ftp://host/b.txt", FtpUri("ftp://host/a.txt").sibling("b.txt").value)
    }

    @Test
    fun `서버 주소는 접두사가 있든 없든 같은 ftp 경로가 된다`() {
        assertEquals("ftp://host", FtpUri.of("host").value)
        assertEquals("ftp://host", FtpUri.of("ftp://host").value)
    }

    @Test
    fun `서버 주소에서 접속할 호스트만 꺼낸다`() {
        assertEquals("host", ftpServerOf("host"))
        assertEquals("host", ftpServerOf("ftp://host"))
    }

    @Test
    fun `ftp 형식 경로만 ftp 경로로 판별한다`() {
        assertTrue(isFtpUri("ftp://host/a.txt"))
        assertFalse(isFtpUri("/storage/a.txt"))
    }

    @Test
    fun `ftp 형식이 아닌 경로로는 FTP 경로를 만들지 않는다`() {
        assertThrows(IllegalArgumentException::class.java) { FtpUri("/storage/a.txt") }
    }

    @Test
    fun `서버에 보내는 경로는 호스트를 뺀 부분이고 서버 루트는 구분자 하나다`() {
        assertEquals("/dir/a.txt", FtpUri("ftp://host/dir/a.txt").serverPath)
        assertEquals("/", FtpUri("ftp://host").serverPath)
    }

    @Test
    fun `하위 경로만 상위로 판별하고 이름이 같은 앞부분인 형제는 하위로 보지 않는다`() {
        assertTrue(FtpUri("ftp://host/dir").isAncestorOf(FtpUri("ftp://host/dir/a.txt")))
        assertTrue(FtpUri("ftp://host/dir/").isAncestorOf(FtpUri("ftp://host/dir/a.txt")))
        assertFalse(FtpUri("ftp://host/dir").isAncestorOf(FtpUri("ftp://host/dir2/a.txt")))
        assertFalse(FtpUri("ftp://host/dir").isAncestorOf(FtpUri("ftp://host/dir")))
    }

    @Test
    fun `디렉터리 안을 차지한 경로는 그 디렉터리의 하위로 판별한다`() {
        // 해석하지 못한 목록 줄은 나온 디렉터리 안을 차지한 것으로 보아(ListedItem.Unreadable) 그 디렉터리의 삭제를 막는다
        assertTrue(FtpUri("ftp://host/dir").isAncestorOf(FtpUri("ftp://host/dir").childPrefix.let(::FtpUri)))
    }

    @Test
    fun `서버 루트의 부모는 없다`() {
        assertEquals(null, FtpUri("ftp://host").parent?.value)
        assertEquals("ftp://host", FtpUri("ftp://host/a.txt").parent?.value)
        assertEquals("ftp://host/dir", FtpUri("ftp://host/dir/a.txt").parent?.value)
    }

    @Test
    fun `FTP 경로의 상위 디렉터리를 구하고 루트의 상위는 루트다`() {
        assertEquals("/a", parentFtpPath("/a/b"))
        assertEquals("/a", parentFtpPath("/a/b/"))
        assertEquals("/", parentFtpPath("/a"))
        assertEquals("/", parentFtpPath("/"))
    }
}
