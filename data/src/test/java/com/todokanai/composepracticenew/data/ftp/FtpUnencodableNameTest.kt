package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NameLocation
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.repository.FtpFileSystem
import com.todokanai.composepracticenew.repository.OperationNotices
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FtpUnencodableNameTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val fixture = SessionManagerFixture()
    private val server = fixture.server(
        mapOf(
            "MKD" to { it.send("257 Created") },
            "RNFR" to { it.send("350 Ready") },
            "RNTO" to { it.send("250 Renamed") },
            "STOR" to { exchange ->
                exchange.data.accept().use { socket ->
                    exchange.send("150 Ok to send data")
                    socket.getInputStream().readBytes()
                }
                exchange.send("226 Transfer complete")
            },
        )
    )

    @After
    fun tearDown() = fixture.close()

    @Test
    fun `적을 수 없는 이름의 새 폴더는 명령을 보내지 않고 실패하며 세션은 유지된다`() {
        connect("ISO-8859-1")

        assertEquals(unencodable("ISO-8859-1"), makeDirectory("가"))
        assertTrue("MKD" !in server.received)
        assertEquals(IoResult.Done, makeDirectory("a"))
        assertEquals(1, server.connectionCount)
    }

    @Test
    fun `적을 수 없는 이름으로 바꾸면 RNFR도 보내지 않고 실패하며 세션은 유지된다`() {
        connect("EUC-KR")

        assertEquals(unencodable("EUC-KR"), rename("a.txt", "😀.txt"))
        assertTrue("RNFR" !in server.received)
        assertEquals(IoResult.Done, rename("a.txt", "가.txt"))
    }

    @Test
    fun `적을 수 없는 이름의 업로드는 데이터 연결을 열지 않고 실패하며 나머지는 올린다`() {
        connect("ISO-8859-1")

        val result = upload("가.txt", "나.txt", "b.txt")

        assertEquals(
            listOf("가.txt", "나.txt").map { it to FailureReason.UnencodableText("ISO-8859-1") },
            (result as IoResult.PartiallyFailed).failures.map { it.path to it.reason }
        )
        assertEquals(1, server.received.count { it == "PASV" })
        assertEquals(1, server.received.count { it == "STOR" })
    }

    @Test
    fun `폴더를 올리면 적을 수 없는 이름의 하위 폴더만 실패로 알리고 그 안을 뺀 나머지는 같은 세션으로 올린다`() {
        connect("ISO-8859-1")
        folder.newFolder("d", "가")
        folder.newFile("d/가/a.txt")
        folder.newFile("d/b.txt")
        folder.newFile("c.txt")

        val result = uploadExisting("d", "c.txt")

        assertEquals(
            mapOf("d/가" to FailureReason.UnencodableText("ISO-8859-1")),
            (result as IoResult.PartiallyFailed).failures.associate { it.path to it.reason }
        )
        assertEquals(1, server.received.count { it == "MKD" })
        assertTrue("CWD" !in server.received)
        assertEquals(2, server.received.count { it == "STOR" })
    }

    @Test
    fun `UTF-8에서는 한글과 이모지 이름을 모두 보낸다`() {
        connect("UTF-8")

        assertEquals(IoResult.Done, makeDirectory("가"))
        assertEquals(IoResult.Done, rename("a", "😀"))
        assertEquals(IoResult.Done, upload("나.txt"))
    }

    @Test
    fun `적을 수 없는 비밀번호는 보내지 않고 로그인 정보를 적을 수 없다고 알린다`() {
        val target = fixture.remoteServerOf(server).copy(password = "비밀", settings = RemoteProtocolSettings.Ftp("ISO-8859-1"))

        assertEquals(ConnectResult.Failed(ConnectFailureReason.CredentialsUnencodable), runBlocking { fixture.manager.connect(target) })
        assertTrue("PASS" !in server.received)
    }

    @Test
    fun `적을 수 없는 아이디는 보내지 않고 로그인 정보를 적을 수 없다고 알린다`() {
        val target = fixture.remoteServerOf(server).copy(userId = "아이디", settings = RemoteProtocolSettings.Ftp("ISO-8859-1"))

        assertEquals(ConnectResult.Failed(ConnectFailureReason.CredentialsUnencodable), runBlocking { fixture.manager.connect(target) })
        assertTrue("USER" !in server.received)
    }

    @Test
    fun `이름 규칙은 연결된 서버의 인코딩으로 적을 수 없는 이름을 거부한다`() {
        val fileSystem = FtpFileSystem(fixture.manager)
        val location = NameLocation.NewIn("ftp://host/r")

        assertTrue(fileSystem.nameViolationsOf("😀", location).isEmpty())
        connect("EUC-KR")
        assertEquals(setOf(FileNameError.NOT_ENCODABLE), fileSystem.nameViolationsOf("😀", location))
        assertTrue(fileSystem.nameViolationsOf("가", location).isEmpty())
    }

    private fun unencodable(encoding: String) = IoResult.ItemFailed(FailureReason.UnencodableText(encoding))

    private fun connect(encoding: String) {
        val target = fixture.remoteServerOf(server).copy(settings = RemoteProtocolSettings.Ftp(encoding))
        assertEquals(ConnectResult.Connected, runBlocking { fixture.manager.connect(target) })
    }

    private fun makeDirectory(name: String): IoResult<Unit> =
        runBlocking { fixture.manager.withBrowsingSession { it.executor.makeDirectory(FtpUri("ftp://host/r").child(name)) } }

    private fun rename(from: String, to: String): IoResult<Unit> = runBlocking {
        val source = FtpUri("ftp://host/r").child(from)
        fixture.manager.withBrowsingSession { it.executor.rename(source, source.sibling(to)) }
    }

    private fun upload(vararg names: String): IoResult<Unit> {
        names.forEach { folder.newFile(it).writeText("x") }
        return uploadExisting(*names)
    }

    private fun uploadExisting(vararg names: String): IoResult<Unit> = runBlocking {
        val sources = names.map { UploadSource(folder.root.resolve(it).path, FtpUri("ftp://host/r").child(it)) }
        fixture.operationSessions.withOperationSession(checkNotNull(fixture.manager.current())) { it.uploader(OperationNotices(), unlimitedThrottle()).upload(sources) {} }
    }
}
