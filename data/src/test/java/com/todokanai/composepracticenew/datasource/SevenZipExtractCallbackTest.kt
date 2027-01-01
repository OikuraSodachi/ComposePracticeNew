package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.TransferTotal
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import kotlinx.coroutines.CancellationException
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class SevenZipExtractCallbackTest {

    private val dir: File = Files.createTempDirectory("rar-extract-callback-test").toFile()
    private val root = File(dir, "out").also { it.mkdirs() }
    private val writer = ArchiveEntryWriter(ExtractionRoot(root), UnexpectedConflictAsk, tracker(), UnexpectedLeftoverDiscarder, {})

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `폴더 항목은 빈 디렉터리로 만든다`() {
        val callback = callbackOf(SevenZipEntryKind.Folder("empty"))

        assertNull(callback.getStream(0, ExtractAskMode.EXTRACT))
        callback.setOperationResult(ExtractOperationResult.OK)

        assertTrue(File(root, "empty").isDirectory)
        assertNull(callback.failure)
    }

    @Test
    fun `내용이 있는 폴더 항목은 폴더만 만들고 실패로 알린 뒤 나머지를 계속 푼다`() {
        val callback = callbackOf(SevenZipEntryKind.FolderWithContent("d"), SevenZipEntryKind.File("a.txt"))

        assertNull(callback.getStream(0, ExtractAskMode.EXTRACT))
        callback.setOperationResult(ExtractOperationResult.OK)
        callback.getStream(1, ExtractAskMode.EXTRACT)!!.write("a".toByteArray())
        callback.setOperationResult(ExtractOperationResult.OK)

        assertTrue(File(root, "d").isDirectory)
        assertEquals("a", File(root, "a.txt").readText())
        assertEquals(listOf(FailedItem("d", FailureReason.ArchiveFolderEntryHasContent)), writer.failures)
        assertNull(callback.failure)
    }

    @Test
    fun `파일 항목은 기록한 내용으로 만든다`() {
        val callback = callbackOf(SevenZipEntryKind.File("d/a.txt"))

        callback.getStream(0, ExtractAskMode.EXTRACT)!!.write("hi".toByteArray())
        callback.setOperationResult(ExtractOperationResult.OK)

        assertEquals("hi", File(root, "d/a.txt").readText())
        assertNull(callback.failure)
    }

    @Test
    fun `OK가 아닌 결과는 항목 경로를 담은 IOException으로 멈추고 이후 콜백도 같은 예외로 멈춘다`() {
        val callback = callbackOf(SevenZipEntryKind.File("a.txt"), SevenZipEntryKind.File("b.txt"))

        callback.getStream(0, ExtractAskMode.EXTRACT)!!.write("x".toByteArray())
        val thrown = assertThrows(IOException::class.java) { callback.setOperationResult(ExtractOperationResult.CRCERROR) }

        assertTrue(thrown.message!!.contains("a.txt"))
        assertSame(thrown, callback.failure)
        assertSame(thrown, assertThrows(IOException::class.java) { callback.getStream(1, ExtractAskMode.EXTRACT) })
        assertTrue(!File(root, "b.txt").exists())
    }

    @Test
    fun `고른 항목 뒤에 건너뛰는 항목의 결과가 오류면 실패는 건너뛴 항목을 가리킨다`() {
        val callback = callbackOf(SevenZipEntryKind.File("picked.txt"), SevenZipEntryKind.File("damaged.txt"))
        callback.getStream(0, ExtractAskMode.EXTRACT)!!.write("x".toByteArray())
        callback.setOperationResult(ExtractOperationResult.OK)

        assertNull(callback.getStream(1, ExtractAskMode.SKIP))
        val thrown = assertThrows(IOException::class.java) { callback.setOperationResult(ExtractOperationResult.DATAERROR) }

        assertEquals(FailureReason.UnreadableArchiveEntry("damaged.txt", "DATAERROR"), (thrown as LocalFailureException).reason)
        assertFalse(File(root, "damaged.txt").exists())
    }

    @Test
    fun `파일을 만들지 못하면 건너뛰지 않고 그 IOException을 보관한다`() {
        File(root, "p").writeText("file")
        val failingWriter = ArchiveEntryWriter(ExtractionRoot(root), { throw IOException("만들 수 없음") }, tracker(), UnexpectedLeftoverDiscarder, {})
        val callback = SevenZipExtractCallback({ SevenZipEntryKind.File("p/a.txt") }, { "p/a.txt" }, { null }, { null }, failingWriter, tracker())

        val thrown = assertThrows(IOException::class.java) { callback.getStream(0, ExtractAskMode.EXTRACT) }

        assertSame(thrown, callback.failure)
        assertEquals(emptyList<FailedItem>(), failingWriter.failures)
    }

    @Test
    fun `구현 오류는 바꾸지 않고 그대로 보관한다`() {
        val bug = IllegalStateException("bug")
        val callback = SevenZipExtractCallback({ throw bug }, { throw bug }, { null }, { null }, writer, tracker())

        assertThrows(IllegalStateException::class.java) { callback.getStream(0, ExtractAskMode.EXTRACT) }

        assertSame(bug, callback.failure)
    }

    @Test
    fun `루트 밖을 가리키는 항목은 쓰지 않고 실패 항목으로만 남긴다`() {
        val callback = callbackOf(SevenZipEntryKind.File("../evil.txt"))

        assertNull(callback.getStream(0, ExtractAskMode.EXTRACT))
        callback.setOperationResult(ExtractOperationResult.OK)

        assertEquals(listOf(FailedItem("../evil.txt", FailureReason.UnsafeArchiveEntryPath)), writer.failures)
        assertNull(callback.failure)
    }

    @Test
    fun `링크 항목은 만들지 않고 링크 실패 항목으로만 남긴다`() {
        val callback = callbackOf(SevenZipEntryKind.Link("d/link"))

        assertNull(callback.getStream(0, ExtractAskMode.EXTRACT))
        callback.setOperationResult(ExtractOperationResult.OK)

        assertEquals(listOf(FailedItem("d/link", FailureReason.UnsupportedLink())), writer.failures)
        assertTrue(root.list()!!.isEmpty())
        assertNull(callback.failure)
    }

    @Test
    fun `건너뛴 항목을 푸는 동안 라이브러리가 진행을 알리면 기록 없이도 진행을 보고해 원래 취소 예외를 남긴다`() {
        val cancelled = CancellationException("취소")
        val cancelling = ByteProgressTracker(1, 1, onProgress = { throw cancelled })
        val callback = SevenZipExtractCallback({ SevenZipEntryKind.File("../evil.txt") }, { "../evil.txt" }, { null }, { null }, writer, cancelling)

        assertNull(callback.getStream(0, ExtractAskMode.EXTRACT))
        assertThrows(CancellationException::class.java) { callback.setCompleted(0) }

        assertSame(cancelled, callback.failure)
    }

    @Test
    fun `마지막 파일을 마친 뒤의 진행 알림에서는 취소를 확인하지 않는다`() {
        val cancelling = ByteProgressTracker(TransferTotal.of(0, 1), 1, onProgress = { throw CancellationException("취소") })
        val callback = SevenZipExtractCallback({ SevenZipEntryKind.File("a.txt") }, { "a.txt" }, { null }, { null }, writer, cancelling)

        callback.getStream(0, ExtractAskMode.EXTRACT)
        callback.setOperationResult(ExtractOperationResult.OK)
        callback.setCompleted(0)

        assertNull(callback.failure)
    }

    @Test
    fun `확인된 비밀번호가 없으면 비밀번호 요청을 실패로 멈춘다`() {
        val callback = SevenZipExtractCallback({ SevenZipEntryKind.File("a.txt") }, { "a.txt" }, { null }, { null }, writer, tracker())

        val thrown = assertThrows(LocalFailureException::class.java) { callback.cryptoGetTextPassword() }

        assertEquals(FailureReason.ArchivePasswordUnverifiable, thrown.reason)
        assertSame(thrown, callback.failure)
    }

    @Test
    fun `확인된 비밀번호가 있으면 그 비밀번호를 준다`() {
        val callback = SevenZipExtractCallback({ SevenZipEntryKind.File("a.txt") }, { "a.txt" }, { null }, { ArchivePassword("pw") }, writer, tracker())

        assertEquals("pw", callback.cryptoGetTextPassword())
    }

    private fun callbackOf(vararg entries: SevenZipEntryKind) = SevenZipExtractCallback({ entries[it] }, { entries[it].path }, { null }, { null }, writer, tracker())

    private fun tracker() = ByteProgressTracker(1, 1, onProgress = {})
}
