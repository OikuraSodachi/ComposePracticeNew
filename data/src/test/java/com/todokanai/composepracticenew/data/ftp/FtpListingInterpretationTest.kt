package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.repository.FtpFileSystem
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FtpListingInterpretationTest {

    private val dir: File = Files.createTempDirectory("ftp-listing-test").toFile()
    private val client = FakeFtpClient().apply { features = setOf("MLST") }
    private val session = FtpSession(client, Dispatchers.IO)
    private val commands = FtpOperationParts(session, Dispatchers.IO)

    @Before
    fun setUp() {
        runBlocking { session.markLoggedIn(home = null) }
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `해석하지 못한 줄과 MLSD 링크 줄은 버리지 않고 받은 순서대로 남긴다`() {
        client.mlsdListings = mapOf("/r" to listOf(PROFTPD_LINK, PURE_FTPD_LINK, UNPARSEABLE_SIZE, "type=file;size=3; a.txt"))

        val items = (runBlocking { commands.listing.listFiles(FtpUri("ftp://host/r")) } as IoResult.Success).value

        assertEquals(
            listOf("ftp://host/r" to PROFTPD_LINK, "ftp://host/r" to PURE_FTPD_LINK, "ftp://host/r" to UNPARSEABLE_SIZE),
            items.filterIsInstance<ListedItem.Unreadable>().map { it.dirPath.value to it.line }
        )
        assertEquals(listOf("a.txt"), items.filterIsInstance<ListedItem.Entry>().map { it.entry.name })
    }

    @Test
    fun `화면 목록은 읽지 못한 줄을 빼고 읽은 항목과 뺀 줄마다의 원인을 돌려준다`() {
        client.mlsdListings = mapOf("/r" to listOf(UNPARSEABLE_SIZE, MLSD_SLASH, "type=file;size=3; a.txt", PROFTPD_LINK))

        val result = runBlocking { FtpFileSystem(managerConnectedWith(client)).listFiles("ftp://host/r") }

        assertEquals(listOf("a.txt"), (result as IoResult.Success).value.entries.map { it.name })
        assertEquals(
            "빠진 줄을 목록 상태로 표시하고 이름 충돌 판정에서 빼도록 돌려줘야 함",
            listOf(
                FailureReason.UnreadableListingEntry(UNPARSEABLE_SIZE),
                FailureReason.UnusableListingEntryName(MLSD_SLASH),
                FailureReason.UnreadableListingEntry(PROFTPD_LINK)
            ),
            result.value.unreadable
        )
    }

    @Test
    fun `LIST 목록의 total 줄과 자신·상위 항목은 해석하지 못한 줄로 남기지 않고 뺀다`() {
        val listClient = FakeFtpClient().apply {
            listHeaderLines = listOf("total 3", "drwxr-xr-x 1 user group 0 Jan  1 00:00 .", "drwxr-xr-x 1 user group 0 Jan  1 00:00 ..")
            remoteFiles = listOf("a.txt")
        }
        val listSession = FtpSession(listClient, Dispatchers.IO)
        runBlocking { listSession.markLoggedIn(home = null) }

        val items = (runBlocking { FtpBrowsingParts(listSession, Dispatchers.IO).listing.listFiles(FtpUri("ftp://host/r")) } as IoResult.Success).value

        assertEquals(listOf("a.txt"), items.map { (it as ListedItem.Entry).entry.name })
    }

    @Test
    fun `MLSD 항목 이름에 경로 구분자나 상위 폴더가 있으면 쓸 수 없는 이름의 줄로 남긴다`() {
        client.mlsdListings = mapOf("/r" to listOf(MLSD_PARENT_ESCAPE, MLSD_SLASH, MLSD_DOT_DOT, "type=file;size=3; a.txt"))

        val items = (runBlocking { commands.listing.listFiles(FtpUri("ftp://host/r")) } as IoResult.Success).value

        assertEquals(listOf(MLSD_PARENT_ESCAPE, MLSD_SLASH, MLSD_DOT_DOT), items.filterIsInstance<ListedItem.Unreadable>().map { it.line })
        assertTrue(items.filterIsInstance<ListedItem.Unreadable>().all { it.cause == ListedItem.Unreadable.Cause.UNUSABLE_NAME })
        assertEquals(listOf("a.txt"), items.filterIsInstance<ListedItem.Entry>().map { it.entry.name })
    }

    @Test
    fun `LIST 항목 이름에 경로 구분자나 상위 폴더가 있으면 쓸 수 없는 이름의 줄로 남긴다`() {
        val escape = "-rw-r--r-- 1 user group 3 Jan  1 00:00 ../x"
        val slash = "-rw-r--r-- 1 user group 3 Jan  1 00:00 a/b"
        val listClient = FakeFtpClient().apply {
            listHeaderLines = listOf(escape, slash)
            remoteFiles = listOf("a.txt")
        }
        val listSession = FtpSession(listClient, Dispatchers.IO)
        runBlocking { listSession.markLoggedIn(home = null) }

        val items = (runBlocking { FtpBrowsingParts(listSession, Dispatchers.IO).listing.listFiles(FtpUri("ftp://host/r")) } as IoResult.Success).value

        assertEquals(listOf(escape, slash), items.filterIsInstance<ListedItem.Unreadable>().map { it.line })
        assertEquals(listOf("a.txt"), items.filterIsInstance<ListedItem.Entry>().map { it.entry.name })
    }

    @Test
    fun `폴더 다운로드는 상위 폴더를 가리키는 이름을 고른 폴더 밖에 쓰지 않고 실패로 알린다`() {
        client.mlsdListings = mapOf("/r" to listOf(MLSD_PARENT_ESCAPE, "type=file;size=3; a.txt"))
        client.streamContent = "abc".toByteArray()

        val result = runBlocking {
            commands.downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
                .download(listOf(DownloadSource(FtpUri("ftp://host/r"), File(dir, "r").path, true)), UnexpectedConflictResolver) {}
        }

        assertEquals(
            IoResult.PartiallyFailed(listOf(FailedItem("r", FailureReason.UnusableListingEntryName(MLSD_PARENT_ESCAPE)))),
            result
        )
        assertEquals(listOf("/r/a.txt"), client.retrieveRequests)
        assertTrue("고른 폴더 밖에 쓰지 않아야 함", dir.listFiles()!!.map { it.name } == listOf("r"))
    }

    @Test
    fun `설정한 인코딩으로 읽지 못한 이름은 같은 이름이 되지 않고 읽지 못한 줄로 남는다`() {
        client.controlEncoding = "UTF-8"
        client.listingEncoding = "EUC-KR"
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=3; 가.txt", "type=file;size=3; 나.txt", "type=file;size=3; a.txt"))

        val items = (runBlocking { commands.listing.listFiles(FtpUri("ftp://host/r")) } as IoResult.Success).value

        assertEquals(
            listOf(ListedItem.Unreadable.Cause.UNDECODABLE, ListedItem.Unreadable.Cause.UNDECODABLE),
            items.filterIsInstance<ListedItem.Unreadable>().map { it.cause }
        )
        assertEquals(listOf("a.txt"), items.filterIsInstance<ListedItem.Entry>().map { it.entry.name })
    }

    @Test
    fun `폴더 다운로드는 설정한 인코딩으로 읽지 못한 이름을 인코딩 실패로 알린다`() {
        client.controlEncoding = "UTF-8"
        client.listingEncoding = "EUC-KR"
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=3; 가.txt", "type=file;size=3; a.txt"))
        client.streamContent = "abc".toByteArray()
        val received = String("type=file;size=3; 가.txt".toByteArray(charset("EUC-KR")), Charsets.UTF_8)

        val result = runBlocking {
            commands.downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
                .download(listOf(DownloadSource(FtpUri("ftp://host/r"), File(dir, "r").path, true)), UnexpectedConflictResolver) {}
        }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("r", FailureReason.UndecodableListingEntry(received)))), result)
        assertEquals(listOf("/r/a.txt"), client.retrieveRequests)
    }

    @Test
    fun `경로가 겹치는 항목은 어느 쪽도 항목으로 돌려주지 않고 읽지 못한 줄로 남긴다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=3; a.txt", "type=dir; a.txt", "type=file;size=3; b.txt"))

        val result = runBlocking { FtpFileSystem(managerConnectedWith(client)).listFiles("ftp://host/r") }

        assertEquals(listOf("b.txt"), (result as IoResult.Success).value.entries.map { it.name })
        assertEquals(
            listOf("type=file;size=3; a.txt", "type=dir; a.txt").map(FailureReason::DuplicatedListingEntry),
            result.value.unreadable
        )
    }

    @Test
    fun `경로가 겹치는 항목은 모두 경로 중복으로 남긴다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=3; a.txt", "type=dir; a.txt", "type=file;size=3; b.txt"))

        val items = (runBlocking { commands.listing.listFiles(FtpUri("ftp://host/r")) } as IoResult.Success).value

        assertEquals(
            listOf(ListedItem.Unreadable.Cause.DUPLICATED_PATH, ListedItem.Unreadable.Cause.DUPLICATED_PATH),
            items.filterIsInstance<ListedItem.Unreadable>().map { it.cause }
        )
    }

    @Test
    fun `짧은 unix mode가 든 MLSD 줄은 해석하지 못한 줄로 남긴다`() {
        client.mlsdListings = mapOf("/r" to listOf(SHORT_UNIX_MODE, "type=file;size=3; a.txt"))

        val items = (runBlocking { commands.listing.listFiles(FtpUri("ftp://host/r")) } as IoResult.Success).value

        assertEquals(listOf(SHORT_UNIX_MODE), items.filterIsInstance<ListedItem.Unreadable>().map { it.line })
        assertEquals(listOf("a.txt"), items.filterIsInstance<ListedItem.Entry>().map { it.entry.name })
    }

    @Test
    fun `지역화된 LIST의 합계 줄(독일어 ls)은 해석하지 못한 줄로 남긴다`() {
        val items = listItems(headerLines = listOf("insgesamt 8"), files = listOf("a.txt"))

        assertEquals(listOf("insgesamt 8"), items.filterIsInstance<ListedItem.Unreadable>().map { it.line })
        assertEquals(listOf("a.txt"), items.filterIsInstance<ListedItem.Entry>().map { it.entry.name })
    }

    @Test
    fun `LIST 해석기가 링크로 읽은 항목은 파일 항목으로 돌려준다`() {
        val items = listItems(headerLines = listOf("lrwxrwxrwx 1 u g 5 Jan 01 00:00 l -> a.txt"), files = emptyList())

        val entry = (items.single() as ListedItem.Entry).entry
        assertEquals(Triple("l", false, "ftp://host/r/l"), Triple(entry.name, entry.isDirectory, entry.path))
    }

    private fun listItems(headerLines: List<String>, files: List<String>): List<ListedItem> {
        val listClient = FakeFtpClient().apply {
            listHeaderLines = headerLines
            remoteFiles = files
        }
        val listSession = FtpSession(listClient, Dispatchers.IO)
        runBlocking { listSession.markLoggedIn(home = null) }
        return (runBlocking { FtpBrowsingParts(listSession, Dispatchers.IO).listing.listFiles(FtpUri("ftp://host/r")) } as IoResult.Success).value
    }

    @Test
    fun `해석하지 못한 줄이 없으면 화면 목록의 읽지 못한 원인은 비어 있다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=3; a.txt"))

        val result = runBlocking { FtpFileSystem(managerConnectedWith(client)).listFiles("ftp://host/r") }

        assertTrue((result as IoResult.Success).value.unreadable.isEmpty())
    }

    @Test
    fun `재귀 삭제는 해석하지 못한 줄만 실패로 알리고 그 줄을 품은 폴더는 지우지 않는다`() {
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir; sub", PROFTPD_LINK, "type=file;size=3; a.txt"),
            "/r/sub" to listOf(UNPARSEABLE_SIZE)
        )

        val result = runBlocking { commands.deletion.delete(listOf(directoryTarget("ftp://host/r"))) {} }

        assertEquals(
            IoResult.PartiallyFailed(
                listOf(
                    FailedItem("r", FailureReason.UnreadableListingEntry("$PROFTPD_LINK")),
                    FailedItem("r/sub", FailureReason.UnreadableListingEntry("$UNPARSEABLE_SIZE"))
                )
            ),
            result
        )
        assertEquals("읽은 파일은 지워야 함", listOf("/r/a.txt"), client.deleteRequests)
        assertTrue("비울 수 없는 폴더에는 RMD를 보내지 않아야 함", client.removeDirectoryRequests.isEmpty())
    }

    @Test
    fun `폴더 다운로드는 해석하지 못한 줄만 실패로 알리고 나머지를 받는다`() {
        client.mlsdListings = mapOf("/r" to listOf(PROFTPD_LINK, UNPARSEABLE_SIZE, "type=file;size=3; a.txt"))
        client.streamContent = "abc".toByteArray()

        val result = runBlocking {
            commands.downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
                .download(listOf(DownloadSource(FtpUri("ftp://host/r"), File(dir, "r").path, true)), UnexpectedConflictResolver) {}
        }

        assertEquals(
            IoResult.PartiallyFailed(
                listOf(
                    FailedItem("r", FailureReason.UnreadableListingEntry("$PROFTPD_LINK")),
                    FailedItem("r", FailureReason.UnreadableListingEntry("$UNPARSEABLE_SIZE"))
                )
            ),
            result
        )
        assertEquals(listOf("/r/a.txt"), client.retrieveRequests)
        assertEquals("abc", File(dir, "r/a.txt").readText())
    }

    @Test
    fun `한 폴더에서 해석하지 못한 줄이 여러 개면 실패는 원인에 담긴 받은 줄로 서로 구분된다`() {
        client.mlsdListings = mapOf("/r" to listOf(PROFTPD_LINK, UNPARSEABLE_SIZE))

        val result = runBlocking { commands.deletion.delete(listOf(directoryTarget("ftp://host/r"))) {} }

        assertEquals(
            "폴더 이름만으로 끝나지 않고 줄이 남아야 함(#347)",
            setOf(PROFTPD_LINK, UNPARSEABLE_SIZE).map { FailedItem("r", FailureReason.UnreadableListingEntry(it)) }.toSet(),
            (result as IoResult.PartiallyFailed).failures.toSet()
        )
    }

    @Test
    fun `빈 줄은 나온 폴더의 실패로 남고 받은 줄은 빈 줄 문구로 보인다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=dir; sub", ""), "/r/sub" to listOf(""))

        val result = runBlocking { commands.deletion.delete(listOf(directoryTarget("ftp://host/r"))) {} }

        assertEquals(
            IoResult.PartiallyFailed(
                listOf(
                    FailedItem("r", FailureReason.UnreadableListingEntry("(빈 줄)")),
                    FailedItem("r/sub", FailureReason.UnreadableListingEntry("(빈 줄)"))
                )
            ),
            result
        )
    }

    @Test
    fun `건너뛰기로 한 폴더 안의 해석하지 못한 줄은 표시 이름과 무관하게 실패로 알리지 않는다`() {
        File(dir, "r/sub").mkdirs()
        client.mlsdListings = mapOf("/r" to listOf("type=dir; sub"), "/r/sub" to listOf(UNPARSEABLE_SIZE))

        val result = runBlocking {
            commands.downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
                .download(listOf(DownloadSource(FtpUri("ftp://host/r"), File(dir, "r").path, true)), WriteConflictResolver { conflict ->
                    if (conflict.name == "sub") ConflictChoice.SKIP else ConflictChoice.PROCEED
                }) {}
        }

        assertEquals("건너뛴 폴더 안인지는 줄이 나온 폴더의 자리로 판정해야 함", IoResult.Done, result)
    }

    private companion object {
        const val SHORT_UNIX_MODE = "type=file;size=3;unix.mode=7; b.txt"
        const val PROFTPD_LINK = "type=OS.unix=symlink;modify=20240101000000; ln1"
        const val PURE_FTPD_LINK = "type=OS.unix=slink:/home/u;modify=20240101000000; ln2"
        const val UNPARSEABLE_SIZE = "type=file;size=abc; bad.txt"
        const val MLSD_PARENT_ESCAPE = "type=file;size=3; ../escape.txt"
        const val MLSD_SLASH = "type=file;size=3; sub/b.txt"
        const val MLSD_DOT_DOT = "type=dir; .."
    }
}
