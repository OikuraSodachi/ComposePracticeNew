package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.data.progress.PreparationProgressReporter
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FtpTreeCollectorListingTest {

    private val client = FakeFtpClient()
    private val session = FtpSession(client, Dispatchers.IO)
    private val commands = FtpOperationParts(session, Dispatchers.IO)

    @Test
    fun `MLSD 서버에서 빈 하위 폴더는 실패가 아닌 빈 폴더로 수집하고 자신·상위 항목은 걸러낸다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=cdir; /r", "type=pdir; /", "type=dir; empty", "type=file;size=3; a.txt"),
            "/r/empty" to listOf("type=cdir; /r/empty", "type=pdir; /r")
        )

        val tree = (runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) } as IoResult.Success).value

        assertEquals(listOf("ftp://host/r/empty" to true, "ftp://host/r/a.txt" to false), tree.map { (it as ListedItem.Entry).entry.let { e -> e.path to e.isDirectory } })
        assertEquals(listOf("MLSD /r", "MLSD /r/empty"), client.listRequests)
    }

    @Test
    fun `MLSD 서버에서 하위 폴더 조회가 550이면 일부만 수집하지 않고 실패를 알린다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/r" to listOf("type=dir; locked"))

        val result = runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.ServerRefused(RemoteStep.LIST_FOLDER, "550 No such directory")), result)
        assertTrue("서버 오류 응답이므로 세션은 유지돼야 함", runBlocking { session.isReady() })
    }

    @Test
    fun `MLSD 서버에서 빈 하위 폴더가 있는 폴더를 삭제할 수 있다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir; empty", "type=file;size=3; a.txt"),
            "/r/empty" to emptyList()
        )

        assertEquals(IoResult.Done, runBlocking { commands.deletion.delete(listOf(directoryTarget("ftp://host/r"))) {} })

        assertEquals(listOf("/r/a.txt"), client.deleteRequests)
    }

    @Test
    fun `MLST를 알리지 않는 서버는 LIST를 쓰고 오류 응답을 실패로 본다`() {
        loggedIn()
        client.serverBehaviors = mapOf("LIST" to ServerBehavior.Refuse(550, "550 No such directory"))

        val result = runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.ServerRefused(RemoteStep.LIST_FOLDER, "550 No such directory")), result)
        assertEquals(listOf("CWD /r", "LIST"), client.listRequests)
    }

    @Test
    fun `LIST 서버에서 디렉터리 이동이 거부되면 LIST를 보내지 않고 실패로 본다`() {
        loggedIn()
        client.serverBehaviors = mapOf("CWD" to ServerBehavior.Refuse(550, "550 No such directory"))

        val result = runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.ServerRefused(RemoteStep.OPEN_FOLDER, "550 No such directory")), result)
        assertEquals(listOf("CWD /r"), client.listRequests)
    }

    @Test
    fun `MLSD 서버가 상위 폴더와 같은 식별값의 하위 폴더를 보여주면 순환으로 보고 더 내려가지 않는다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir;unique=801U10; a", "type=file;size=3; a.txt"),
            "/r/a" to listOf("type=dir;unique=801U10; loop")
        )

        val result = runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.FolderCycle("/r/a/loop")), result)
        assertEquals(listOf("MLSD /r", "MLSD /r/a"), client.listRequests)
    }

    @Test
    fun `MLSD 서버에서 상위가 아닌 폴더와 식별값이 같은 폴더는 순환이 아니므로 수집한다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir;unique=801U10; a", "type=dir;unique=801U10; b"),
            "/r/a" to listOf("type=file;size=3;unique=801U11; x"),
            "/r/b" to listOf("type=file;size=3;unique=801U11; x")
        )

        val tree = (runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) } as IoResult.Success).value

        assertEquals(listOf("ftp://host/r/a", "ftp://host/r/a/x", "ftp://host/r/b", "ftp://host/r/b/x"), tree.map { (it as ListedItem.Entry).entry.path })
    }

    @Test
    fun `식별값은 대소문자를 구분한다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir;unique=AbC; a"),
            "/r/a" to listOf("type=dir;UNIQUE=abc; b"),
            "/r/a/b" to emptyList()
        )

        val tree = (runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) } as IoResult.Success).value

        assertEquals(listOf("ftp://host/r/a", "ftp://host/r/a/b"), tree.map { (it as ListedItem.Entry).entry.path })
    }

    @Test
    fun `시작 폴더로 돌아오는 순환은 시작 폴더의 식별값을 모르므로 한 단계 더 내려간 뒤 감지한다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListingOf = { path -> if (path.startsWith("/r")) listOf("type=dir;unique=801U10; self") else null }

        val result = runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.FolderCycle("/r/self/self")), result)
        assertEquals(listOf("MLSD /r", "MLSD /r/self"), client.listRequests)
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `LIST 서버가 하위 경로마다 같은 하위 폴더를 보여주면 경로 한도에서 멈추고 판별할 수 없음을 알린다`() {
        loggedIn()
        client.remoteDirectories = listOf("a")

        val result = runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        val tooLong = "/r" + "/a".repeat(2047)
        assertEquals(IoResult.ItemFailed(FailureReason.PathTooLong("$tooLong", 4096, true)), result)
        assertEquals(2047, client.listRequests.count { it == "LIST" })
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `식별값을 보내지 않는 MLSD 서버도 경로 한도에서 멈추고 판별할 수 없음을 알린다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListingOf = { listOf("type=dir; a") }

        val result = runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.PathTooLong("/r${"/a".repeat(2047)}", 4096, true)), result)
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `식별값이 모두 달라도 경로 한도에서 멈추며 판별할 수 없다는 설명은 붙이지 않는다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListingOf = { path -> listOf("type=dir;unique=$path/a; a") }

        val result = runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.PathTooLong("/r${"/a".repeat(2047)}", 4096, false)), result)
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `식별값이 있는 폴더에서 경로 한도에 이르러도 경로 위에 식별값 없는 폴더가 있으면 판별할 수 없음을 알린다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListingOf = { path -> if (path.endsWith("/u")) listOf("type=dir;unique=$path/yy; yy") else listOf("type=dir; u") }

        val result = runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.PathTooLong("/r${"/u/yy".repeat(819)}", 4096, true)), result)
    }

    @Test
    fun `순환한 폴더는 다운로드하지 않고 로컬 폴더도 만들지 않는다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.streamContent = "data".toByteArray()
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir;unique=801U10; a", "type=file;size=3; a.txt"),
            "/r/a" to listOf("type=dir;unique=801U10; loop")
        )
        val dir = Files.createTempDirectory("ftp-tree-listing-test").toFile()
        try {
            val target = File(dir, "r")

            val result = runBlocking { commands.downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle()).download(sources = listOf(DownloadSource(FtpUri("ftp://host/r"), target.path, true)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

            assertEquals(IoResult.ItemFailed(FailureReason.FolderCycle("/r/a/loop")), result)
            assertTrue("전송을 시작하지 않아야 함", client.retrieveRequests.isEmpty())
            assertFalse("로컬 폴더를 만들지 않아야 함", target.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `들어갔다 나온 폴더의 식별값은 형제 폴더를 순환으로 보지 않도록 빠진다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir;unique=A; a", "type=dir;unique=B; b"),
            "/r/a" to emptyList(),
            "/r/b" to listOf("type=dir;unique=A; c"),
            "/r/b/c" to emptyList()
        )

        val tree = (runBlocking { commands.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) } as IoResult.Success).value

        assertEquals(listOf("ftp://host/r/a", "ftp://host/r/b", "ftp://host/r/b/c"), tree.map { (it as ListedItem.Entry).entry.path })
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `LIST 서버에서 상위를 가리키는 링크가 여럿이어도 메모리 상한에서 멈추고 판별할 수 없음을 알린다`() {
        loggedIn()
        client.remoteDirectories = listOf("a", "b")
        val limited = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = SMALL_LIMIT_BYTES)

        val result = runBlocking { limited.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        val reason = (result as IoResult.ItemFailed).reason as FailureReason.TooManyEntries
        assertTrue("$reason", reason.path.startsWith("/r/a"))
        assertTrue("$reason", reason.cycleUndecidable)
        assertTrue(client.listRequests.toString(), client.listRequests.count { it == "LIST" } <= SMALL_LIMIT_BYTES / 170)
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `식별값이 모두 다른 큰 트리도 메모리 상한에서 멈추며 판별할 수 없다는 설명은 붙이지 않는다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListingOf = { path -> (0 until 10).map { "type=dir;unique=$path/d$it; d$it" } }
        val limited = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = SMALL_LIMIT_BYTES)

        val result = runBlocking { limited.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        val reason = (result as IoResult.ItemFailed).reason as FailureReason.TooManyEntries
        assertTrue("$reason", reason.path.startsWith("/r/d0"))
        assertFalse("$reason", reason.cycleUndecidable)
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `식별값 없는 폴더를 끝내고 나온 뒤 상한에 이르면 판별할 수 없다는 설명은 붙이지 않는다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListingOf = { path ->
            when {
                path == "/r" -> listOf("type=dir; u", "type=dir;unique=D; d")
                path == "/r/u" -> emptyList()
                else -> (0 until 10).map { "type=dir;unique=$path/d$it; d$it" }
            }
        }
        val limited = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = SMALL_LIMIT_BYTES)

        val result = runBlocking { limited.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        val reason = (result as IoResult.ItemFailed).reason as FailureReason.TooManyEntries
        assertTrue("$reason", reason.path.startsWith("/r/d"))
        assertFalse("$reason", reason.cycleUndecidable)
    }

    @Test
    fun `받는 동안의 메모리 추정치가 상한 안이면 상한에 가까워도 끝까지 수집한다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/$DEEP_NAME" to listOf("type=file;size=1; a"))
        val exact = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = 1358)

        val tree = (runBlocking { exact.trees.collectRemoteTree(FtpUri(DEEP_PATH), PreparationProgressReporter({})) } as IoResult.Success).value

        assertEquals(listOf("$DEEP_PATH/a"), tree.map { (it as ListedItem.Entry).entry.path })
        assertEquals(
            IoResult.ItemFailed(FailureReason.TooManyEntries("/$DEEP_NAME", false)),
            runBlocking { FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = 1357).trees.collectRemoteTree(FtpUri(DEEP_PATH), PreparationProgressReporter({})) }
        )
    }

    @Test
    fun `받는 동안의 추정치가 상한 안이면 이름 길이와 폴더 깊이와 무관하게 끝까지 수집한다`() {
        loggedIn()
        client.features = setOf("MLST")
        for (dirName in listOf(10, 500, 4084).map { "d".repeat(it) }) {
            for (name in listOf(1, 40, 255).map { "n".repeat(it) }) {
                val line = "type=file;size=1; $name"
                client.mlsdListings = mapOf("/$dirName" to listOf(line))
                val prefixLength = "ftp://host/$dirName/".length
                val receiving = 250L + 2L * prefixLength + 4L * (line.length + 2)
                val case = "폴더 이름 ${dirName.length}자, 항목 이름 ${name.length}자"

                val collected = runBlocking { FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = receiving).trees.collectRemoteTree(FtpUri("ftp://host/$dirName"), PreparationProgressReporter({})) }
                assertTrue("$case: $collected", collected is IoResult.Success)
                assertEquals(
                    case,
                    IoResult.ItemFailed(FailureReason.TooManyEntries("/$dirName", false)),
                    runBlocking { FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = receiving - 1).trees.collectRemoteTree(FtpUri("ftp://host/$dirName"), PreparationProgressReporter({})) }
                )
            }
        }
    }

    @Test
    fun `깊은 폴더의 큰 목록은 항목 경로의 앞부분까지 세어 받는 동안 멈춘다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/$DEEP_NAME" to List(2000) { "type=file;size=1; a" })
        val limited = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = 1024L * 1024)

        val result = runBlocking { limited.trees.collectRemoteTree(FtpUri(DEEP_PATH), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.TooManyEntries("/$DEEP_NAME", false)), result)
        assertTrue("받는 동안 멈췄다면 목록이 남아 있어야 함", client.lastListingStream!!.available() > 0)
    }

    @Test
    fun `줄을 CR로만 끝내는 목록도 줄마다 세어 받는 동안 멈춘다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.listingLineEnd = "\r"
        client.mlsdListings = mapOf("/$DEEP_NAME" to List(2000) { "type=file;size=1; a" })
        val limited = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = 1024L * 1024)

        val result = runBlocking { limited.trees.collectRemoteTree(FtpUri(DEEP_PATH), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.TooManyEntries("/$DEEP_NAME", false)), result)
        assertTrue("받는 동안 멈췄다면 목록이 남아 있어야 함", client.lastListingStream!!.available() > 0)
    }

    @Test
    fun `목록 하나가 받는 동안 메모리 상한을 넘으면 끝까지 받지 않고 그 폴더를 실패로 알리며 세션은 유지한다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/r" to (0 until 1000).map { "type=file;size=1; f$it" })
        val limited = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = SMALL_LIMIT_BYTES)

        val result = runBlocking { limited.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.TooManyEntries("/r", false)), result)
        assertTrue("데이터 연결만 실패했으므로 세션은 유지돼야 함", runBlocking { session.isReady() })
    }

    @Test
    fun `받는 동안의 메모리 상한은 받기 시작할 때 남은 상한이다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir;unique=A; a", "type=dir;unique=B; b"),
            "/r/a" to (0 until 20).map { "type=file;size=1; f$it" },
            "/r/b" to (0 until 20).map { "type=file;size=1; f$it" }
        )
        val limited = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = 10L * 1024)

        val result = runBlocking { limited.trees.collectRemoteTree(FtpUri("ftp://host/r"), PreparationProgressReporter({})) }

        assertEquals(IoResult.ItemFailed(FailureReason.TooManyEntries("/r/b", false)), result)
    }

    @Test
    fun `메모리 상한이 0 이하면 명령 실행기를 만들지 않는다`() {
        assertThrows(IllegalArgumentException::class.java) { FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = 0) }
        assertThrows(IllegalArgumentException::class.java) { FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = -1) }
    }

    @Test
    fun `화면 목록에는 트리 수집의 메모리 상한을 두지 않는다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf("/r" to (0 until 1000).map { "type=file;size=1; f$it" })
        val limited = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = SMALL_LIMIT_BYTES)

        val listing = runBlocking { limited.listing.listFiles(FtpUri("ftp://host/r")) }

        assertEquals(1000, (listing as IoResult.Success).value.size)
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `메모리 상한에 이른 폴더는 하위 항목을 하나도 지우지 않고 실패를 알린다`() {
        loggedIn()
        client.remoteDirectories = listOf("a", "b")
        client.remoteFiles = listOf("x.txt")
        val limited = FtpOperationParts(session, Dispatchers.IO, treeMemoryLimitBytes = SMALL_LIMIT_BYTES)

        val result = runBlocking { limited.deletion.delete(listOf(directoryTarget("ftp://host/r"))) {}.singleItemResult() }

        assertTrue(result.toString(), result is IoResult.ItemFailed)
        assertEquals(emptyList<String>(), client.deleteRequests)
        assertEquals(emptyList<String>(), client.removeDirectoryRequests)
    }

    @Test
    fun `순환한 폴더는 하위 항목을 하나도 지우지 않고 실패를 알린다`() {
        loggedIn()
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir;unique=801U10; a", "type=file;size=3; a.txt"),
            "/r/a" to listOf("type=dir;unique=801U10; loop")
        )

        val result = runBlocking { commands.deletion.delete(listOf(directoryTarget("ftp://host/r"))) {}.singleItemResult() }

        assertEquals(IoResult.ItemFailed(FailureReason.FolderCycle("/r/a/loop")), result)
        assertEquals(emptyList<String>(), client.deleteRequests)
        assertEquals(emptyList<String>(), client.removeDirectoryRequests)
    }

    private fun loggedIn() = runBlocking { session.markLoggedIn(home = null) }

    private companion object {
        const val SMALL_LIMIT_BYTES = 16L * 1024
        const val TEST_TIMEOUT_MILLIS = 10_000L
        val DEEP_NAME = "p".repeat(500)
        val DEEP_PATH = "ftp://host/$DEEP_NAME"
    }
}
