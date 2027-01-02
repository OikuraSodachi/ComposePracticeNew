package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.repository.ProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LateCancelLocalResultTest {

    private val dir: File = Files.createTempDirectory("late-cancel-test").toFile()
    private val a = File(dir, "a.txt").apply { writeText("AAAA") }
    private val b = File(dir, "b.txt").apply { writeText("BBBB") }
    private val out = File(dir, "out").apply { mkdirs() }
    private val sources = linkedSetOf(a.path, b.path)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `마지막 파일을 복사하는 중 취소하면 복사 결과를 돌려준다`() {
        val result = resultOrNullIfCancelled { transfer().copy(sources, out.path, UnexpectedConflictResolver, cancellingOn("b.txt")) }

        assertEquals(IoResult.Done, result)
        assertEquals("BBBB", File(out, "b.txt").readText())
    }

    @Test
    fun `남은 파일이 있을 때 취소하면 다음 파일을 복사하지 않고 취소한다`() {
        val result = resultOrNullIfCancelled { transfer().copy(sources, out.path, UnexpectedConflictResolver, cancellingOn("a.txt")) }

        assertNull(result)
        assertEquals("AAAA", File(out, "a.txt").readText())
        assertFalse(File(out, "b.txt").exists())
    }

    @Test
    fun `마지막 파일을 옮기는 중 취소하면 원본까지 지우고 결과를 돌려준다`() {
        val result = resultOrNullIfCancelled { transfer().move(sources, out.path, UnexpectedConflictResolver, cancellingOn("b.txt")) }

        assertEquals(IoResult.Done, result)
        assertFalse(b.exists())
    }

    @Test
    fun `폴더 안의 남은 파일이 있을 때 취소하면 같은 저장소의 이동도 멈춘다`() {
        val folder = File(dir, "folder").apply { mkdirs() }
        listOf("x.txt", "y.txt").forEach { File(folder, it).writeText("XX") }
        File(out, "folder").mkdirs()
        val merging = LocalTreeTransfer(isSamePartition = { _, _ -> true }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = resultOrNullIfCancelled {
            val job = coroutineContext.job
            merging.move(setOf(folder.path), out.path, { ConflictChoice.PROCEED }, afterItem(job) { job.cancel() })
        }

        assertNull(result)
        assertEquals(1, folder.list()!!.size)
    }

    @Test
    fun `마지막 항목을 지우는 중 취소하면 실패 항목을 담은 결과를 돌려준다`() {
        val result = resultOrNullIfCancelled {
            val job = coroutineContext.job
            LocalEntryMutator(Dispatchers.IO) { file -> if (file == b) job.cancel(); refusingDeletionOf(a)(file) }.delete(sources, checking(job))
        }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("a.txt", deletionRefusedAt(a)))), result)
        assertFalse(b.exists())
    }

    @Test
    fun `남은 항목이 있을 때 취소하면 나머지를 지우지 않고 취소한다`() {
        val result = resultOrNullIfCancelled {
            val job = coroutineContext.job
            LocalEntryMutator(Dispatchers.IO) { file -> job.cancel(); refusingDeletionOf()(file) }.delete(sources, checking(job))
        }

        assertNull(result)
        assertTrue(b.exists())
    }

    @Test
    fun `압축의 마지막 항목을 푸는 중 취소하면 결과를 돌려준다`() {
        assertEquals(IoResult.Done, unzipCancellingOn("b.txt"))
        assertEquals("BBBB", File(out, "b.txt").readText())
    }

    @Test
    fun `압축에 남은 항목이 있을 때 취소하면 다음 항목을 풀지 않고 취소한다`() {
        assertNull(unzipCancellingOn("a.txt"))
        assertEquals("AAAA", File(out, "a.txt").readText())
        assertFalse(File(out, "b.txt").exists())
    }

    @Test
    fun `압축 안의 이름을 바꾼 사본으로 교체하는 중 취소하면 결과를 돌려준다`() {
        val zip = zipOf(a, b)
        val target = ArchiveEntryTarget(zip.path, listingIdOf(ZipFile(zip).use { zf -> zf.fileHeaders.map(::zipEntryInfoOf) }), ArchiveFolderPath.ROOT, ArchiveEntryKey.Item(0))

        val result = resultOrNullIfCancelled { ZipArchiveEdit(rewrite(), Dispatchers.IO).rename(target, "c.txt", onNameTaken = OnNameTaken.FAIL, cancellingOnCommit()) }

        assertEquals(IoResult.Done, result)
        assertEquals(setOf("c.txt", "b.txt"), namesOf(zip))
    }

    @Test
    fun `압축에 추가한 사본으로 교체하는 중 취소하면 결과를 돌려준다`() {
        val zip = zipOf(a)

        val result = resultOrNullIfCancelled {
            ZipArchiveAppend(rewrite(), Dispatchers.IO).addFiles(setOf(b.path), zip.path, ArchiveFolderPath.ROOT, UnexpectedConflictResolver, UnexpectedPasswordProvider, cancellingOnCommit())
        }

        assertEquals(IoResult.Done, result)
        assertEquals(setOf("a.txt", "b.txt"), namesOf(zip))
    }

    @Test
    fun `취소한 뒤 입출력 실패로 작업이 멈추면 실패가 아니라 취소로 끝낸다`() {
        assertNull(compressFailingAfterCancel())
        assertEquals(emptyList<String>(), out.list()!!.toList())
    }

    private fun compressFailingAfterCancel(): IoResult<Unit>? = resultOrNullIfCancelled {
        val job = coroutineContext.job
        val failing = object : ArchiveCompressor {
            override fun refusalOf(source: ArchiveSource): FailureReason? = null

            override fun write(entries: List<ArchiveSource>, output: File, password: ArchivePassword?, tracker: ByteProgressTracker) {
                job.cancel()
                throw IOException("쓰기 실패")
            }
        }
        LocalArchiveCompression(mapOf(ArchiveFormat.ZIP to failing), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO).compress(sources, out.path, "archive", ArchiveFormat.ZIP, password = null, checking(job))
    }

    private fun rewrite() = ZipArchiveRewrite({ Long.MAX_VALUE }, {}, UnexpectedLeftoverDiscarder, Dispatchers.IO)

    private fun namesOf(zip: File): Set<String> = ZipFile(zip).use { zf -> zf.fileHeaders.mapTo(HashSet()) { it.fileName } }

    private fun zipOf(vararg files: File): File = File(dir, "src.zip").also { zip ->
        ZipOutputStream(zip.outputStream()).use { zos ->
            files.forEach { file ->
                zos.putNextEntry(ZipEntry(file.name))
                zos.write(file.readBytes())
                zos.closeEntry()
            }
        }
    }

    private fun unzipCancellingOn(name: String): IoResult<Unit>? {
        val zip = zipOf(a, b)
        return resultOrNullIfCancelled {
            LocalArchiveExtraction(setOf(ZipArchiveExtractor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO)
                .unzip(zip.path, out.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider, cancellingOn(name))
        }
    }

    private fun transfer() = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

    private fun resultOrNullIfCancelled(operation: suspend CoroutineScope.() -> IoResult<Unit>): IoResult<Unit>? = runBlocking {
        var result: IoResult<Unit>? = null
        launch { result = operation() }.join()
        result
    }

    private fun CoroutineScope.cancellingOn(name: String): ProgressListener {
        val job = coroutineContext.job
        return listener(job, onInvoke = { if ((it as? ProgressPhase.Bytes)?.currentFile?.name == name) job.cancel() })
    }

    private fun CoroutineScope.cancellingOnCommit(): ProgressListener {
        val job = coroutineContext.job
        return listener(job, onInvoke = { if (it is ProgressPhase.Bytes && it.fileIndex == it.fileCount && it.currentFile == null) job.cancel() })
    }

    private fun checking(job: Job) = listener(job)

    private fun afterItem(job: Job, action: () -> Unit) = listener(job, onAfterItem = { action() })

    private fun listener(job: Job, onInvoke: (ProgressPhase) -> Unit = {}, onAfterItem: (ProgressPhase) -> Unit = {}) = object : ProgressListener {
        override fun invoke(phase: ProgressPhase) {
            job.ensureActive()
            onInvoke(phase)
        }

        override fun afterItem(phase: ProgressPhase) = onAfterItem(phase)
    }
}
