package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.toNonEmptySetOrNull
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executors

class ZipQuestionSuspensionTest {

    private val dir: File = Files.createTempDirectory("zip-question-test").toFile()
    private val archives: File = File(dir, "archives").apply { mkdirs() }
    private val added: File = File(dir, "a.txt").apply { writeText("new") }
    private val ioThread = Executors.newSingleThreadExecutor()
    private val ioDispatcher = ioThread.asCoroutineDispatcher()
    private val rewrite = ZipArchiveRewrite({ Long.MAX_VALUE }, {}, UnexpectedLeftoverDiscarder, ioDispatcher)
    private val append = ZipArchiveAppend(rewrite, ioDispatcher)
    private val edit = ZipArchiveEdit(rewrite, ioDispatcher)

    @After
    fun tearDown() {
        ioDispatcher.close()
        dir.deleteRecursively()
    }

    @Test
    fun `추가하다 덮어쓸지 묻는 동안 IO 스레드를 다른 작업이 쓸 수 있다`() =
        assertThreadFreeWhileAsking(zipOf("a.txt"), ::addOverwriting)

    @Test
    fun `추가하다 비밀번호를 묻는 동안 IO 스레드를 다른 작업이 쓸 수 있다`() =
        assertThreadFreeWhileAsking(encryptedZipOf("secret.txt"), ::addToEncrypted)

    @Test
    fun `옮기다 덮어쓸지 묻는 동안 IO 스레드를 다른 작업이 쓸 수 있다`() =
        assertThreadFreeWhileAsking(zipOf("a.txt", "dir/a.txt"), ::moveOverwriting)

    @Test
    fun `추가하다 덮어쓸지 묻는 중에 취소하면 원본만 남고 다시 고칠 수 있다`() =
        assertUntouchedWhenCancelledWhileAsking(zipOf("a.txt"), ::addOverwriting)

    @Test
    fun `추가하다 비밀번호를 묻는 중에 취소하면 원본만 남고 다시 고칠 수 있다`() =
        assertUntouchedWhenCancelledWhileAsking(encryptedZipOf("secret.txt"), ::addToEncrypted)

    @Test
    fun `옮기다 덮어쓸지 묻는 중에 취소하면 원본만 남고 다시 고칠 수 있다`() =
        assertUntouchedWhenCancelledWhileAsking(zipOf("a.txt", "dir/a.txt"), ::moveOverwriting)

    private fun assertThreadFreeWhileAsking(zip: File, operation: suspend (File, suspend () -> Unit) -> IoResult<Unit>) = runBlocking {
        var ranWhileAsking: Unit? = null

        val result = operation(zip) {
            val otherWork = CompletableDeferred<Unit>()
            ioThread.execute { otherWork.complete(Unit) }
            ranWhileAsking = withTimeoutOrNull(TIMEOUT_MILLIS) { otherWork.await() }
        }

        assertNotNull("묻는 동안 IO 스레드가 막혀 있다", ranWhileAsking)
        assertEquals(IoResult.Done, result)
    }

    private fun assertUntouchedWhenCancelledWhileAsking(zip: File, operation: suspend (File, suspend () -> Unit) -> IoResult<Unit>) = runBlocking {
        val before = zip.readBytes()
        val asking = CompletableDeferred<Unit>()
        var result: IoResult<Unit>? = null

        val cancelled = launch(Dispatchers.Default) { result = operation(zip) { asking.complete(Unit); awaitCancellation() } }
        withTimeout(TIMEOUT_MILLIS) {
            asking.await()
            cancelled.cancelAndJoin()
        }

        assertNull(result)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf(zip.name), archives.list()!!.toList())
        assertEquals(IoResult.Done, withTimeout(TIMEOUT_MILLIS) { operation(zip) {} })
    }

    private suspend fun addOverwriting(zip: File, onAsk: suspend () -> Unit): IoResult<Unit> =
        append.addFiles(setOf(added.path), zip.path, ArchiveFolderPath.ROOT, proceedingAfter(onAsk), UnexpectedPasswordProvider) {}

    private suspend fun addToEncrypted(zip: File, onAsk: suspend () -> Unit): IoResult<Unit> {
        val passwords = ArchivePasswordProvider { _, _ -> onAsk(); ArchivePassword(PASSWORD) }
        return append.addFiles(setOf(added.path), zip.path, ArchiveFolderPath.ROOT, UnexpectedConflictResolver, passwords) {}
    }

    private suspend fun moveOverwriting(zip: File, onAsk: suspend () -> Unit): IoResult<Unit> {
        val selection = ArchiveEntrySelection<ArchiveEntryKey.Placed>(zip.path, listingOf(zip), ArchiveFolderPath.ROOT, setOf(ArchiveEntryKey.Item(0)).toNonEmptySetOrNull()!!)
        return edit.move(selection, ArchiveFolderPath(listOf("dir")), proceedingAfter(onAsk)) {}
    }

    private fun proceedingAfter(onAsk: suspend () -> Unit) = WriteConflictResolver { onAsk(); ConflictChoice.PROCEED }

    private fun listingOf(zip: File): ArchiveListingId = ZipFile(zip).use { zf -> listingIdOf(zf.fileHeaders.map(::zipEntryInfoOf)) }

    private fun zipOf(vararg names: String): File = zipOf(names.toList(), password = null) { ZipParameters() }

    private fun encryptedZipOf(vararg names: String): File = zipOf(names.toList(), PASSWORD) {
        ZipParameters().apply {
            isEncryptFiles = true
            encryptionMethod = EncryptionMethod.AES
            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
        }
    }

    private fun zipOf(names: List<String>, password: String?, parameters: () -> ZipParameters): File = File(archives, "a.zip").also { file ->
        ZipFile(file, password?.toCharArray()).use { zf ->
            names.forEach { name -> zf.addStream(name.byteInputStream(), parameters().apply { fileNameInZip = name }) }
        }
    }

    private companion object {
        const val PASSWORD = "pw"
        const val TIMEOUT_MILLIS = 5_000L
    }
}
