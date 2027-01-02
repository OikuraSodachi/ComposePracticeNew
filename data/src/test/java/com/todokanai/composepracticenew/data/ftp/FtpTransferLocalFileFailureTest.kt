package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileSystemRefusal
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.repository.OperationNotices
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class FtpTransferLocalFileFailureTest {

    private val dir: File = Files.createTempDirectory("ftp-local-failure-test").toFile()

    private val client = FakeFtpClient()

    private val session = FtpSession(client, Dispatchers.IO)

    private val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
    private val uploader = FtpOperationParts(session, Dispatchers.IO).uploader(OperationNotices(), unlimitedThrottle())

    @Before
    fun setUp() {
        runBlocking { session.markLoggedIn(home = null) }
        client.streamContent = byteArrayOf(1)
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `받을 파일의 상위 폴더를 만들지 못하면 그 폴더와 만들지 못한 이유를 알린다`() {
        val occupied = File(dir, "file").apply { writeText("x") }
        val target = File(occupied, "a.txt")

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), target.path, false)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

        assertEquals(IoResult.ItemFailed(FailureReason.FileSystemRefused(occupied.path, FileSystemRefusal.AlreadyExists)), result)
    }

    @Test
    fun `받을 폴더의 상위 폴더를 만들지 못하면 그 폴더와 만들지 못한 이유를 알린다`() {
        val occupied = File(dir, "file").apply { writeText("x") }

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r"), File(occupied, "r").path, true)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

        assertEquals(IoResult.ItemFailed(FailureReason.FileSystemRefused(occupied.path, FileSystemRefusal.AlreadyExists)), result)
    }

    @Test
    fun `받는 중 로컬 파일을 열지 못하면 앱이 끊은 전송의 서버 응답은 알리지 않는다`() {
        val target = File(dir, "sub/a.txt")
        val removingFolder = object : FtpCommandSession {
            override suspend fun <T> withConnectedClient(block: suspend (FtpCommandClient) -> IoResult.SingleResult<T>): IoResult.SingleResult<T> {
                target.parentFile!!.deleteRecursively()
                return session.withConnectedClient(block)
            }
        }
        client.onCompletePending = { false }
        val interrupted = FtpOperationParts(session, Dispatchers.IO).let { parts -> FtpDownloader(removingFolder, parts.trees, DataCommandRunner(session), UnexpectedLeftoverDiscarder, unlimitedThrottle(), Dispatchers.IO) }

        val result = runBlocking { interrupted.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), target.path, false)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

        assertEquals(null, ((result as IoResult.ItemFailed).reason as FailureReason.TransferFailed).reply)
        assertTrue(runBlocking { session.isReady() })
    }

    @Test
    fun `열 수 없는 로컬 파일을 올리면 STOR를 보내지 않고 이 항목만 실패한다`() {
        val result = runBlocking { uploader.upload(listOf(UploadSource(File(dir, "missing.txt").path, FtpUri("ftp://host/r/a.txt")))) {}.singleItemResult() }

        assertTrue("로컬 파일 실패는 이 항목의 실패여야 함: $result", result is IoResult.ItemFailed)
        assertEquals("서버 파일을 비우는 STOR를 보내면 안 됨", emptyList<String>(), client.storeRequests)
        assertTrue(runBlocking { session.isReady() })
    }

    @Test
    fun `열 수 있는 로컬 파일은 STOR로 올린다`() {
        val local = File(dir, "a.txt").apply { writeText("A") }

        val result = runBlocking { uploader.upload(listOf(UploadSource(local.path, FtpUri("ftp://host/r/a.txt")))) {}.singleItemResult() }

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("/r/a.txt"), client.storeRequests)
    }

    @Test
    fun `쓸 수 없는 로컬 경로로 받으면 이 항목만 실패하고 세션은 유지된다`() {
        val directoryAsTarget = File(dir, "target").apply { mkdirs() }

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), directoryAsTarget.path, false)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

        assertTrue("로컬 파일 실패는 이 항목의 실패여야 함: $result", result is IoResult.ItemFailed)
        assertTrue("로컬 파일 실패로 세션이 끝나면 안 됨", runBlocking { session.isReady() })
    }

    @Test
    fun `다운로드의 상위 폴더는 세션 블록에 들어가기 전에 만든다`() {
        val target = File(dir, "sub/a.txt")
        var parentExistedAtBlock: Boolean? = null
        val observing = object : FtpCommandSession {
            override suspend fun <T> withConnectedClient(block: suspend (FtpCommandClient) -> IoResult.SingleResult<T>): IoResult.SingleResult<T> {
                parentExistedAtBlock = target.parentFile!!.exists()
                return session.withConnectedClient(block)
            }
        }
        val dataCommands = DataCommandRunner(session)
        val observed = FtpOperationParts(session, Dispatchers.IO).let { parts -> FtpDownloader(observing, parts.trees, dataCommands, UnexpectedLeftoverDiscarder, unlimitedThrottle(), Dispatchers.IO) }

        val result = runBlocking { observed.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), target.path, false)), resolveConflict = UnexpectedConflictResolver) {} }

        assertEquals(IoResult.Done, result)
        assertEquals(true, parentExistedAtBlock)
    }

    @Test
    fun `폴더 업로드는 원격 폴더가 이미 있어 생성이 거부돼도 안의 파일을 올린다`() {
        val folder = File(dir, "r").apply { mkdirs() }
        File(folder, "a.txt").writeText("A")
        client.serverBehaviors = mapOf("MKD" to ServerBehavior.Refuse(550, "550 Already exists"))

        val result = runBlocking { uploader.upload(listOf(UploadSource(folder.path, FtpUri("ftp://host/r")))) {}.singleItemResult() }

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("/r"), client.makeDirectoryRequests)
        assertEquals(listOf("/r/a.txt"), client.storeRequests)
    }

    @Test
    fun `이미 있는 빈 폴더를 올리면 성공하고 확인한 위치가 현재 디렉터리로 기록된다`() {
        val folder = File(dir, "r").apply { mkdirs() }
        client.serverBehaviors = mapOf("MKD" to ServerBehavior.Refuse(550, "550 Already exists"))

        val result = runBlocking { uploader.upload(listOf(UploadSource(folder.path, FtpUri("ftp://host/r")))) {}.singleItemResult() }

        assertEquals(IoResult.Done, result)
        assertEquals("/r", client.workingDirectory)
    }

    @Test
    fun `만들 수도 없고 있지도 않은 빈 폴더는 MKD 거부 응답으로 실패하고 세션은 유지된다`() {
        val folder = File(dir, "r").apply { mkdirs() }
        client.serverBehaviors = mapOf("MKD" to ServerBehavior.Refuse(550, "550 No write access"))
        client.onChangeWorkingDirectory = { false }

        val result = runBlocking { uploader.upload(listOf(UploadSource(folder.path, FtpUri("ftp://host/r")))) {}.singleItemResult() }

        assertTrue("폴더가 없는데 성공으로 보고하면 안 됨: $result", result is IoResult.Failure)
        assertTrue("MKD의 거부 응답을 알려야 함: $result", ((result as IoResult.ItemFailed).reason as FailureReason.ServerRefused).let { it.step == RemoteStep.MAKE_FOLDER && it.reply.contains("No write access") })
        assertTrue(runBlocking { session.isReady() })
    }

    @Test
    fun `폴더 자신을 만들지 못하면 올린 폴더 이름으로 실패를 알린다`() {
        val folder = File(dir, "r").apply { mkdirs() }
        client.serverBehaviors = mapOf("MKD" to ServerBehavior.Refuse(550, "550 No write access"))
        client.onChangeWorkingDirectory = { false }

        val result = runBlocking { uploader.upload(listOf(UploadSource(folder.path, FtpUri("ftp://host/r")))) {} }

        val failure = (result as IoResult.PartiallyFailed).failures.single()
        assertEquals(folder.name, failure.path)
        assertTrue("MKD의 거부 응답을 알려야 함: $failure", (failure.reason as FailureReason.ServerRefused).let { it.step == RemoteStep.MAKE_FOLDER && it.reply.contains("No write access") })
    }

    @Test
    fun `여러 항목 중 열 수 없는 파일이 있으면 그 항목만 실패로 알리고 나머지를 올린다`() {
        val local = File(dir, "b.txt").apply { writeText("B") }

        val result = runBlocking {
            uploader.upload(listOf(UploadSource(File(dir, "missing.txt").path, FtpUri("ftp://host/r/missing.txt")), UploadSource(local.path, FtpUri("ftp://host/r/b.txt")))) {}
        }

        assertEquals(listOf("missing.txt"), (result as IoResult.PartiallyFailed).failures.map { it.path })
        assertEquals(listOf("/r/b.txt"), client.storeRequests)
    }

    @Test
    fun `폴더 생성 거부를 확인하는 중 연결이 끊기면 남은 항목을 시도하지 않는다`() {
        val folder = File(dir, "r").apply { mkdirs() }
        File(folder, "a.txt").writeText("A")
        client.serverBehaviors = mapOf(
            "MKD" to ServerBehavior.Refuse(550, "550 Already exists"),
            "CWD" to ServerBehavior.Fail(IOException("read timed out"))
        )

        val result = runBlocking { uploader.upload(listOf(UploadSource(folder.path, FtpUri("ftp://host/r")))) {}.singleItemResult() }

        assertTrue("연결 끊김은 숨기면 안 됨: $result", result is IoResult.ConnectionLost)
        assertEquals(emptyList<String>(), client.storeRequests)
        assertFalse(runBlocking { session.isReady() })
    }

    @Test
    fun `폴더 업로드 중 원격 폴더 생성에서 연결이 끊기면 남은 항목을 시도하지 않는다`() {
        val folder = File(dir, "r").apply { mkdirs() }
        File(folder, "a.txt").writeText("A")
        client.serverBehaviors = mapOf("MKD" to ServerBehavior.Fail(IOException("read timed out")))

        val result = runBlocking { uploader.upload(listOf(UploadSource(folder.path, FtpUri("ftp://host/r")))) {}.singleItemResult() }

        assertTrue("연결 끊김은 숨기면 안 됨: $result", result is IoResult.ConnectionLost)
        assertEquals(emptyList<String>(), client.storeRequests)
        assertFalse(runBlocking { session.isReady() })
    }


    @Test
    fun `상대 로컬 경로로는 받을 원천을 만들 수 없다`() {
        assertThrows(IllegalArgumentException::class.java) { DownloadSource(FtpUri("ftp://host/a"), "a.txt", isDirectory = false) }
    }
}
