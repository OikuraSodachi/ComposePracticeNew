package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.data.progress.PreparationProgressReporter
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.repository.OperationNotices
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.apache.commons.net.ftp.FTPConnectionClosedException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import java.net.SocketTimeoutException
import java.nio.file.Files

@RunWith(Parameterized::class)
class FtpCommandContractTest internal constructor(private val command: CommandRow, private val behavior: BehaviorColumn) {

    private val dir: File = Files.createTempDirectory("ftp-contract-test").toFile()
    private val client = FakeFtpClient()
    private val session = FtpSession(client, Dispatchers.IO)
    private val parts = FtpOperationParts(session, Dispatchers.IO)
    private val browsing = FtpBrowsingParts(session, Dispatchers.IO)
    private val downloader = parts.downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
    private val uploader = parts.uploader(OperationNotices(), unlimitedThrottle())

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `서버 동작에 맞는 결과를 내고 세션 유지 여부를 지킨다`() {
        command.prepare(client)
        behavior.serverBehavior?.let { client.serverBehaviors = mapOf(command.ftpName to it) }
        if (behavior != BehaviorColumn.NOT_CONNECTED) runBlocking { session.markLoggedIn(home = null) }
        val run = suspend { command.run(Fixture(parts, browsing, downloader, uploader, dir)) }

        when (expectedOutcome(command, behavior)) {
            Outcome.ITEM_FAILED -> {
                val result = runBlocking { run() }
                assertTrue("$result", result is IoResult.ItemFailed)
                val text = (behavior.serverBehavior as ServerBehavior.Refuse).text
                assertEquals(IoResult.ItemFailed(FailureReason.ServerRefused(requireNotNull(command.step), text, command.mayHaveHiddenEntries)), result)
                assertEquals("거부 응답 뒤에는 기다릴 응답이 없다", 0, client.completePendingCalls)
                assertSessionKept()
            }
            Outcome.CONTINUES -> {
                assertEquals(IoResult.Done, runBlocking { run() })
                assertSessionKept()
            }
            Outcome.CONNECTION_LOST -> {
                assertTrue(runBlocking { run() } is IoResult.ConnectionLost)
                assertSessionEnded()
            }
            Outcome.NOT_SENT -> {
                assertTrue(runBlocking { run() } is IoResult.ConnectionLost)
                assertEquals(emptyList<String>(), client.sentCommands)
            }
            Outcome.THROWS -> {
                assertThrows(IllegalStateException::class.java) { runBlocking { run() } }
                assertSessionEnded()
            }
        }
    }

    private fun assertSessionKept() {
        assertTrue(runBlocking { session.isReady() })
        assertEquals(0, client.disconnectCalls)
    }

    private fun assertSessionEnded() {
        assertFalse(runBlocking { session.isReady() })
        assertEquals(1, client.disconnectCalls)
    }

    internal class Fixture(val parts: FtpOperationParts<*>, val browsing: FtpBrowsingParts<*>, val downloader: FtpDownloader, val uploader: FtpUploader, val dir: File)

    internal class CommandRow(
        val ftpName: String,
        val name: String = ftpName,
        val step: RemoteStep? = null,
        val mayHaveHiddenEntries: Boolean = false,
        val refused: Outcome = Outcome.ITEM_FAILED,
        val prepare: (FakeFtpClient) -> Unit = {},
        val run: suspend (Fixture) -> IoResult<*>
    ) {
        override fun toString(): String = name
    }

    internal enum class BehaviorColumn(val serverBehavior: ServerBehavior?) {
        REFUSED_450(ServerBehavior.Refuse(450, "450 Requested file action not taken")),
        REFUSED_550(ServerBehavior.Refuse(550, "550 Requested action not taken")),
        CONNECTION_CLOSED(ServerBehavior.Fail(FTPConnectionClosedException("Connection closed without indication."))),
        REPLY_TIMEOUT(ServerBehavior.Fail(SocketTimeoutException("Read timed out"))),
        UNEXPECTED_EXCEPTION(ServerBehavior.Fail(IllegalStateException("구현 오류"))),
        NOT_CONNECTED(null),
    }

    internal enum class Outcome { ITEM_FAILED, CONTINUES, CONNECTION_LOST, NOT_SENT, THROWS }

    companion object {
        private val commands = listOf(
            CommandRow("LIST", step = RemoteStep.LIST_FOLDER) { it.parts.listing.listFiles(FtpUri("ftp://host/r")) },
            CommandRow("LIST", step = RemoteStep.LIST_FOLDER, name = "LIST(트리 수집)") { it.parts.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) },
            CommandRow("CWD", step = RemoteStep.OPEN_FOLDER, name = "CWD(화면 목록)") { it.parts.listing.listFiles(FtpUri("ftp://host/r")) },
            CommandRow("CWD", step = RemoteStep.OPEN_FOLDER, name = "CWD(트리 수집)") { it.parts.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) },
            CommandRow("MLSD", step = RemoteStep.LIST_FOLDER, prepare = { it.features = setOf("MLST"); it.mlsdListings = mapOf("/r" to emptyList()) }) {
                it.parts.listing.listFiles(FtpUri("ftp://host/r"))
            },
            CommandRow("RENAME", step = RemoteStep.RENAME) { it.browsing.executor.rename(FtpUri("ftp://host/r/a.txt"), FtpUri("ftp://host/r/b.txt")) },
            CommandRow("DELE", step = RemoteStep.DELETE_FILE) { it.parts.deletion.delete(listOf(fileTarget("ftp://host/r/a.txt"))) {}.singleItemResult() },
            CommandRow("MKD", step = RemoteStep.MAKE_FOLDER) { it.browsing.executor.makeDirectory(FtpUri("ftp://host/r/new")) },
            CommandRow(
                "RMD",
                step = RemoteStep.REMOVE_FOLDER,
                mayHaveHiddenEntries = true,
                prepare = { it.features = setOf("MLST"); it.mlsdListings = mapOf("/r/d" to emptyList()) }
            ) {
                it.parts.deletion.delete(listOf(directoryTarget("ftp://host/r/d"))) {}.singleItemResult()
            },
            CommandRow("MLST", refused = Outcome.CONTINUES, prepare = { it.streamContent = "data".toByteArray() }) {
                it.downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), File(it.dir, "a.txt").path, false)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult()
            },
            CommandRow("RETR", step = RemoteStep.DOWNLOAD, prepare = { it.streamContent = "data".toByteArray() }) {
                it.downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), File(it.dir, "a.txt").path, false)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult()
            },
            CommandRow("STOR", step = RemoteStep.UPLOAD, prepare = { it.streamContent = "data".toByteArray() }) {
                val local = File(it.dir, "a.txt").apply { writeText("A") }
                it.uploader.upload(listOf(UploadSource(local.path, FtpUri("ftp://host/r/a.txt")))) {}.singleItemResult()
            },
        )

        private val behaviors = BehaviorColumn.entries

        private fun expectedOutcome(command: CommandRow, behavior: BehaviorColumn): Outcome = when (behavior) {
            BehaviorColumn.REFUSED_450, BehaviorColumn.REFUSED_550 -> command.refused
            BehaviorColumn.CONNECTION_CLOSED, BehaviorColumn.REPLY_TIMEOUT -> Outcome.CONNECTION_LOST
            BehaviorColumn.UNEXPECTED_EXCEPTION -> Outcome.THROWS
            BehaviorColumn.NOT_CONNECTED -> Outcome.NOT_SENT
        }

        @JvmStatic
        @Parameterized.Parameters(name = "{0} × {1}")
        fun parameters(): List<Array<Any>> = commands.flatMap { command -> behaviors.map { arrayOf(command, it) } }
    }
}
