package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.data.progress.IndeterminateProgressReporter
import com.todokanai.composepracticenew.data.progress.PreparationProgressReporter
import com.todokanai.composepracticenew.data.progress.ProgressThrottle
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.IndeterminatePhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class FtpTreeProgressTest {

    private val client = FakeFtpClient()
    private val session = FtpSession(client, Dispatchers.IO)
    private val commands = FtpOperationParts(session, Dispatchers.IO)

    @Test
    fun `수집하는 동안 받은 항목마다 찾은 항목 수를 알린다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir; sub", "type=file;size=1; a.txt"),
            "/r/sub" to listOf("type=file;size=1; b.txt")
        )
        val reported = mutableListOf<ProgressPhase>()

        runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), everyEntry { reported += it }) }

        assertEquals(
            listOf(IndeterminatePhase.Preparing(1, "sub"), IndeterminatePhase.Preparing(2, "b.txt"), IndeterminatePhase.Preparing(3, "a.txt")),
            reported
        )
    }

    @Test
    fun `수집 중 진행 보고가 취소를 알리면 남은 폴더를 조회하지 않고 멈춘다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir; sub"),
            "/r/sub" to listOf("type=file;size=1; b.txt")
        )

        assertThrows(CancellationException::class.java) {
            runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), everyEntry { throw CancellationException("cancelled") }) }
        }
        assertEquals(listOf("MLSD /r"), client.listRequests)
    }

    @Test
    fun `재귀 삭제는 지우는 동안 처리한 항목 수를 알리고 시작 폴더를 지우기 전까지 100%를 알리지 않는다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=1; a.txt", "type=file;size=1; b.txt"))
        val deleting = mutableListOf<ProgressPhase>()

        runBlocking { commands.deletion.delete(listOf(directoryTarget("ftp://host/r"))) { if (it !is IndeterminatePhase) deleting += it } }

        assertEquals(listOf(ProgressPhase.Counted(0, passedOver = 0, 3, "b.txt"), ProgressPhase.Counted(1, passedOver = 0, 3, "a.txt"), ProgressPhase.Counted(2, passedOver = 0, 3, "r")), deleting)
        assertTrue(deleting.all { it.asCounted().percent < 100 })
    }

    @Test
    fun `여러 대상을 지우면 모든 대상을 먼저 모으고 작업 전체의 항목 수 기준으로 진행을 알린다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=1; a.txt"))
        val reported = mutableListOf<ProgressPhase>()

        runBlocking { commands.deletion.delete(listOf(fileTarget("ftp://host/x.txt"), directoryTarget("ftp://host/r"))) { reported += it } }

        val firstDeletion = reported.indexOfFirst { it !is IndeterminatePhase }
        assertEquals(IndeterminatePhase.Preparing(1, "x.txt"), reported.first())
        assertTrue(reported.take(firstDeletion).all { it is IndeterminatePhase })
        assertEquals(
            listOf(ProgressPhase.Counted(0, passedOver = 0, 3, "x.txt"), ProgressPhase.Counted(1, passedOver = 0, 3, "a.txt"), ProgressPhase.Counted(2, passedOver = 0, 3, "r")),
            reported.drop(firstDeletion)
        )
    }

    @Test
    fun `읽지 못한 항목과 그 때문에 지울 수 없는 폴더는 넘어간 항목으로 센다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir; sub"),
            "/r/sub" to listOf("type=file;size=1; a.txt", "type=file;size=abc; bad.txt")
        )
        val reported = mutableListOf<ProgressPhase>()

        runBlocking { commands.deletion.delete(listOf(directoryTarget("ftp://host/r"), fileTarget("ftp://host/x.txt"))) { reported += it } }

        assertEquals(
            listOf(
                ProgressPhase.Counted(0, passedOver = 0, 5, "type=file;size=abc; bad.txt"),
                ProgressPhase.Counted(1, passedOver = 1, 5, "a.txt"),
                ProgressPhase.Counted(2, passedOver = 1, 5, "sub"),
                ProgressPhase.Counted(3, passedOver = 2, 5, "r"),
                ProgressPhase.Counted(4, passedOver = 3, 5, "x.txt")
            ),
            reported.filterIsInstance<ProgressPhase.Counted>()
        )
    }

    @Test
    fun `하위 항목을 지우다 연결이 끊기면 대상 폴더를 처리한 것으로 알리지 않는다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=1; a.txt"))
        client.onDeleteFile = { throw SocketTimeoutException("Read timed out") }
        val reported = mutableListOf<ProgressPhase>()

        val result = runBlocking { commands.deletion.delete(listOf(directoryTarget("ftp://host/r"))) { reported += it } }

        assertTrue("$result", result is IoResult.ConnectionLost)
        assertEquals(listOf(ProgressPhase.Counted(0, passedOver = 0, 2, "a.txt")), reported.filterIsInstance<ProgressPhase.Counted>())
    }

    @Test
    fun `여러 대상 중 일부가 실패해도 나머지를 지우고 대상 이름 아래 실패를 모아 알린다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/r" to listOf("type=dir; sub"), "/r/sub" to listOf("type=file;size=1; x.txt"))
        client.onDeleteFile = { path -> path != "/a.txt" && path != "/r/sub/x.txt" }

        val result = runBlocking { commands.deletion.delete(listOf(fileTarget("ftp://host/a.txt"), directoryTarget("ftp://host/r"), fileTarget("ftp://host/ok.txt"))) {} }

        assertEquals(
            IoResult.PartiallyFailed(listOf(FailedItem("a.txt", FailureReason.ServerRefused(RemoteStep.DELETE_FILE, "550 Permission denied")), FailedItem("r/sub/x.txt", FailureReason.ServerRefused(RemoteStep.DELETE_FILE, "550 Permission denied")))),
            result
        )
        assertEquals(listOf("/a.txt", "/r/sub/x.txt", "/ok.txt"), client.deleteRequests)
    }

    @Test
    fun `트리를 모으지 못한 대상은 지우지 않고 실패로 알리며 다른 대상은 지운다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/ok" to emptyList())

        val result = runBlocking { commands.deletion.delete(listOf(directoryTarget("ftp://host/missing"), directoryTarget("ftp://host/ok"))) {} }

        assertEquals(listOf("missing"), (result as IoResult.PartiallyFailed).failures.map { it.path })
        assertEquals(listOf("/ok"), client.removeDirectoryRequests)
    }

    @Test
    fun `여러 대상을 지우는 중 연결이 끊기면 남은 대상을 시도하지 않는다`() {
        loggedIn()
        client.onDeleteFile = { throw SocketTimeoutException("Read timed out") }

        val result = runBlocking { commands.deletion.delete(listOf(fileTarget("ftp://host/a.txt"), fileTarget("ftp://host/b.txt"))) {} }

        assertTrue("$result", result is IoResult.ConnectionLost)
        assertEquals(listOf("/a.txt"), client.deleteRequests)
    }

    @Test
    fun `파일 삭제는 명령을 보내기 전에 진행을 알려 그 보고에서 취소를 받는다`() {
        loggedIn()
        val reporter = ProgressListener { if (it !is IndeterminatePhase) throw CancellationException("cancelled") }

        assertThrows(CancellationException::class.java) {
            runBlocking { commands.deletion.delete(listOf(fileTarget("ftp://host/r/a.txt")), reporter) }
        }
        assertEquals(emptyList<String>(), client.deleteRequests)
    }

    @Test
    fun `여러 파일을 지우는 중 취소하면 지운 파일은 그대로 두고 남은 파일에 명령을 보내지 않는다`() {
        loggedIn()
        var counted = 0
        val reporter = ProgressListener { if (it !is IndeterminatePhase && ++counted == 2) throw CancellationException("cancelled") }

        assertThrows(CancellationException::class.java) {
            runBlocking { commands.deletion.delete(listOf(fileTarget("ftp://host/r/a.txt"), fileTarget("ftp://host/r/b.txt")), reporter) }
        }
        assertEquals(listOf("/r/a.txt"), client.deleteRequests)
        assertEquals(emptyList<String>(), client.storeRequests)
    }

    private fun everyEntry(onProgress: ProgressListener) = PreparationProgressReporter(IndeterminateProgressReporter(onProgress, ProgressThrottle(intervalNanos = 0)))

    private fun loggedIn() = runBlocking { session.markLoggedIn(home = null) }
}
