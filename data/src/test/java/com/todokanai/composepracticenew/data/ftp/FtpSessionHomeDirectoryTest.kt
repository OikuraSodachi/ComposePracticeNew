package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.ConnectResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Test

class FtpSessionHomeDirectoryTest {

    private val fixture = SessionManagerFixture()

    @After
    fun tearDown() = fixture.close()

    @Test
    fun `로그인 직후의 현재 디렉터리를 세션의 홈과 현재 디렉터리로 기록한다`() {
        val result = fixture.connect(fixture.server(mapOf("PWD" to { it.send("257 \"/home/u\" is the current directory") })))

        assertEquals(ConnectResult.Connected, result)
        assertEquals("/home/u", fixture.clients.single().homeDirectory)
        assertEquals("/home/u", fixture.clients.single().workingDirectory)
    }

    @Test
    fun `서버가 PWD를 거부해도 연결하고 홈은 모르는 채로 둔다`() {
        val result = fixture.connect(fixture.server(mapOf("PWD" to { it.send("502 Command not implemented") })))

        assertEquals(ConnectResult.Connected, result)
        assertNull(fixture.clients.single().homeDirectory)
        assertNull(fixture.clients.single().workingDirectory)
    }

    @Test
    fun `다시 연결하면 새 세션이 새 연결의 홈을 현재 디렉터리로 기록한다`() {
        val server = fixture.server(mapOf("PWD" to { it.send("257 \"/home/${it.connectionIndex}\" is the current directory") }))
        fixture.connect(server)
        runBlocking { fixture.manager.disconnect() }

        val result = fixture.connect(server)

        assertEquals(ConnectResult.Connected, result)
        assertNotSame("다시 연결하면 이전 세션의 클라이언트를 다시 쓰지 않는다", fixture.clients[0], fixture.clients[1])
        assertEquals("/home/1", fixture.clients[1].homeDirectory)
        assertEquals("/home/1", fixture.clients[1].workingDirectory)
    }
}
