package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipArchiveAppendTest {

    private val dir: File = Files.createTempDirectory("zip-append-test").toFile()
    private val local: File = File(dir, "local").apply { mkdirs() }
    private val archives: File = File(dir, "archives").apply { mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `이름으로 단일 ZIP만 추가할 수 있다고 판정한다`() {
        val rewrite = ZipArchiveRewrite({ Long.MAX_VALUE }, {}, UnexpectedLeftoverDiscarder, Dispatchers.IO)

        assertTrue(rewrite.canModify("a.zip"))
        assertTrue(rewrite.canModify("A.ZIP"))
        assertFalse(rewrite.canModify("a.zip.001"))
        assertFalse(rewrite.canModify("a.z01"))
        assertFalse(rewrite.canModify("a.rar"))
        assertFalse(rewrite.canModify("a.7z"))
    }

    @Test
    fun `안쪽 폴더에 파일과 폴더를 넣고 기존 항목은 그대로 둔다`() {
        val zip = zipOf("a.zip", "d/old.txt")
        val file = localFile("new.txt", "new")
        localFile("sub/inner.txt", "inner")

        val result = add(setOf(file.path, File(local, "sub").path), zip, listOf("d"))

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("d/old.txt" to "d/old.txt", "d/new.txt" to "new", "d/sub/" to "", "d/sub/inner.txt" to "inner"), contentsOf(zip))
        assertEquals(listOf("a.zip"), archives.list()!!.toList())
    }

    @Test
    fun `U+FFFD가 든 이름의 항목이 있는 ZIP에 추가해도 기존 이름을 그대로 둔다`() {
        val zip = zipOf("a.zip", "a\uFFFD.txt")

        val result = add(setOf(localFile("b\uFFFD.txt", "new").path), zip)

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("a\uFFFD.txt" to "a\uFFFD.txt", "b\uFFFD.txt" to "new"), contentsOf(zip))
    }

    @Test
    fun `이름을 해석하지 못한 항목이 있는 ZIP에는 추가하지 않고 원본을 그대로 둔다`() {
        val zip = File(archives, "a.zip")
        ZipOutputStream(zip.outputStream(), Charset.forName("MS949")).use { zos ->
            zos.putNextEntry(ZipEntry("한글.txt"))
            zos.closeEntry()
        }
        val before = zip.readBytes()

        val result = add(setOf(localFile("b.txt", "new").path), zip)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryNameUnreadable), result)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), archives.list()!!.toList())
    }

    @Test
    fun `같은 이름의 폴더는 묻지 않고 합친다 — 폴더 항목 없이 경로에만 있는 폴더도 같다`() {
        val zip = zipOf("a.zip", "sub/old.txt")
        localFile("sub/new.txt", "new")

        val result = add(setOf(File(local, "sub").path), zip)

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("sub/old.txt" to "sub/old.txt", "sub/new.txt" to "new"), contentsOf(zip))
    }

    @Test
    fun `같은 이름의 파일을 덮어쓰기로 답하면 기존 항목을 새 내용으로 바꾼다`() {
        val zip = zipOf("a.zip", "a.txt", "b.txt")
        val asked = mutableListOf<WriteConflict>()

        val result = add(setOf(localFile("a.txt", "new").path), zip, resolver = answering(ConflictChoice.PROCEED, asked))

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(WriteConflict("a.txt", "a.zip", WriteConflictKind.File)), asked)
        assertEquals(mapOf("a.txt" to "new", "b.txt" to "b.txt"), contentsOf(zip))
    }

    @Test
    fun `표기만 다른 이름도 내용 보기와 같은 자리면 묻고, 덮어쓰면 그 자리의 기존 항목을 모두 바꾼다`() {
        val zip = zipOf("a.zip", "./docs/a.txt", "docs//a.txt", "b.txt")
        val asked = mutableListOf<WriteConflict>()

        val result = add(setOf(localFile("a.txt", "new").path), zip, listOf("docs"), resolver = answering(ConflictChoice.PROCEED, asked))

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(WriteConflict("a.txt", "a.zip/docs", WriteConflictKind.File)), asked)
        assertEquals(mapOf("docs/a.txt" to "new", "b.txt" to "b.txt"), contentsOf(zip))
    }

    @Test
    fun `표기만 다른 이름의 폴더도 묻지 않고 합친다`() {
        val zip = zipOf("a.zip", "./sub/old.txt")
        localFile("sub/new.txt", "new")

        val result = add(setOf(File(local, "sub").path), zip)

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("./sub/old.txt" to "./sub/old.txt", "sub/new.txt" to "new"), contentsOf(zip))
    }

    @Test
    fun `같은 이름의 파일을 건너뛰면 압축 파일을 다시 쓰지 않는다`() {
        val zip = zipOf("a.zip", "a.txt")
        val before = zip.readBytes()

        val result = add(setOf(localFile("a.txt", "new").path), zip, resolver = answering(ConflictChoice.SKIP))

        assertEquals(IoResult.Done, result)
        assertArrayEquals(before, zip.readBytes())
    }

    @Test
    fun `파일 자리에 폴더를 넣으려 하면 건너뛰기만 묻고 그 안쪽도 넣지 않는다`() {
        val zip = zipOf("a.zip", "x")
        val before = zip.readBytes()
        localFile("x/inner.txt", "inner")
        val asked = mutableListOf<WriteConflict>()

        val result = add(setOf(File(local, "x").path), zip, resolver = answering(ConflictChoice.SKIP, asked))

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(WriteConflict("x", "a.zip", WriteConflictKind.TypeMismatch)), asked)
        assertArrayEquals(before, zip.readBytes())
    }

    @Test
    fun `넣을 항목에 압축 파일 자신이 있으면 바꾸지 않고 실패한다`() {
        val zip = zipOf("a.zip", "a.txt")
        val before = zip.readBytes()

        val itself = add(setOf(zip.path), zip)
        val inFolder = add(setOf(archives.path), zip)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveAddedIntoItself("a.zip")), itself)
        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveAddedIntoItself("a.zip")), inFolder)
        assertArrayEquals(before, zip.readBytes())
    }

    @Test
    fun `ZIP이 아닌 압축 파일은 열지 않고 실패한다`() {
        val rar = File(archives, "a.rar").apply { writeText("not a zip") }

        val result = add(setOf(localFile("a.txt", "a").path), rar)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveNotModifiable("a.rar")), result)
        assertEquals("not a zip", rar.readText())
    }

    @Test
    fun `암호화된 항목이 있으면 비밀번호를 확인한 뒤 새 파일도 그 비밀번호로 AES 암호화한다`() {
        val zip = zipOf("a.zip", "plain.txt")
        ZipFile(zip, "pw".toCharArray()).use { it.addFile(localFile("secret.txt", "hidden"), aes()) }
        val prompts = mutableListOf<ArchivePasswordPrompt>()
        val passwords = ArchivePasswordProvider { _, prompt -> prompts += prompt; if (prompts.size == 1) ArchivePassword("wrong") else ArchivePassword("pw") }

        val result = add(setOf(localFile("new.txt", "new").path), zip, passwords = passwords)

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(ArchivePasswordPrompt.FIRST, ArchivePasswordPrompt.WRONG), prompts)
        ZipFile(zip).use { zf -> assertTrue(zf.getFileHeader("new.txt").isEncrypted) }
        assertEquals("new", contentsOf(zip, "pw")["new.txt"])
    }

    @Test
    fun `같은 압축 파일에 대한 추가는 차례로 실행해 앞의 추가가 넣은 항목을 지우지 않는다`() = runBlocking {
        val zip = zipOf("a.zip", "a.txt")
        val append = appendOf()
        val asked = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<ConflictChoice>()
        val waitingAnswer = WriteConflictResolver { asked.complete(Unit); answer.await() }
        val first = async(Dispatchers.Default) {
            append.addFiles(setOf(localFile("a.txt", "new").path), zip.path, ArchiveFolderPath.ROOT, waitingAnswer, UnexpectedPasswordProvider) {}
        }
        asked.await()
        val second = async(Dispatchers.Default) {
            append.addFiles(setOf(localFile("b.txt", "b").path), zip.path, ArchiveFolderPath.ROOT, UnexpectedConflictResolver, UnexpectedPasswordProvider) {}
        }

        assertNull(withTimeoutOrNull(300) { second.await() })
        answer.complete(ConflictChoice.PROCEED)

        assertEquals(IoResult.Done, first.await())
        assertEquals(IoResult.Done, second.await())
        assertEquals(mapOf("a.txt" to "new", "b.txt" to "b"), contentsOf(zip))
    }

    @Test
    fun `쓰는 중에 취소하면 취소를 전파하고 원본을 그대로 두며 임시 사본을 지운다`() {
        val zip = zipOf("a.zip", "a.txt")
        val before = zip.readBytes()
        val cancelled = CancellationException("취소")
        val onProgress = ProgressListener { phase -> if (phase is ProgressPhase.Bytes && phase.currentFile?.name == "new.txt") throw cancelled }

        val thrown = assertThrows(CancellationException::class.java) {
            add(setOf(localFile("new.txt", "x".repeat(100_000)).path), zip, onProgress = onProgress)
        }

        assertEquals(cancelled.message, thrown.message)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), archives.list()!!.toList())
    }

    @Test
    fun `교체 전에 입출력 실패하면 실패로 알리고 원본을 그대로 두며 임시 사본을 지운다`() {
        val zip = zipOf("a.zip", "a.txt")
        val before = zip.readBytes()
        val append = ZipArchiveAppend(ZipArchiveRewrite({ Long.MAX_VALUE }, { throw IOException("기록 실패") }, UnexpectedLeftoverDiscarder, Dispatchers.IO), Dispatchers.IO)

        val result = add(setOf(localFile("new.txt", "new").path), zip, append = append)

        assertTrue(result is IoResult.ItemFailed)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), archives.list()!!.toList())
    }

    @Test
    fun `공간이 부족하면 아무것도 쓰지 않고 실패한다`() {
        val zip = zipOf("a.zip", "a.txt")
        val before = zip.readBytes()
        val append = ZipArchiveAppend(ZipArchiveRewrite({ 0L }, {}, UnexpectedLeftoverDiscarder, Dispatchers.IO), Dispatchers.IO)

        val result = add(setOf(localFile("new.txt", "new").path), zip, append = append)

        assertEquals(IoResult.ItemFailed(FailureReason.NotEnoughSpace(zip.length() + 3, 0)), result)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), archives.list()!!.toList())
    }

    @Test
    fun `폴더 자리에 파일을 넣으려 하면 건너뛰기만 묻고 넣지 않는다`() {
        val zip = zipOf("a.zip", "x/inner.txt")
        val before = zip.readBytes()
        val asked = mutableListOf<WriteConflict>()

        val result = add(setOf(localFile("x", "f").path), zip, resolver = answering(ConflictChoice.SKIP, asked))

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(WriteConflict("x", "a.zip", WriteConflictKind.TypeMismatch)), asked)
        assertArrayEquals(before, zip.readBytes())
    }

    @Test
    fun `넣는 항목끼리 이름이 겹치면 기존 항목과 같이 묻는다`() {
        val zip = zipOf("a.zip", "b.txt")
        val asked = mutableListOf<WriteConflict>()

        val result = add(setOf(localFile("p/a.txt", "1").path, localFile("q/a.txt", "2").path), zip, resolver = answering(ConflictChoice.PROCEED, asked))

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(WriteConflict("a.txt", "a.zip", WriteConflictKind.File)), asked)
        assertEquals(1, ZipFile(zip).use { zf -> zf.fileHeaders.count { it.fileName == "a.txt" } })
    }

    @Test
    fun `풀 수 없는 경로의 기존 항목은 겹침으로 보지 않는다`() {
        val zip = zipOf("a.zip", "../a.txt")

        val result = add(setOf(localFile("a.txt", "new").path), zip)

        assertEquals(IoResult.Done, result)
        val contents = contentsOf(zip)
        assertTrue(contents.containsKey("../a.txt"))
        assertEquals("new", contents["a.txt"])
    }

    @Test
    fun `암호화된 항목이 없으면 비밀번호를 묻지 않고 새 파일도 암호화하지 않는다`() {
        val zip = zipOf("a.zip", "plain.txt")

        assertEquals(IoResult.Done, add(setOf(localFile("new.txt", "new").path), zip))

        ZipFile(zip).use { assertFalse(it.getFileHeader("new.txt").isEncrypted) }
    }

    @Test
    fun `덮어써도 공간 검사에 원본 크기를 한 번만 센다`() {
        val zip = zipOf("a.zip", "a.txt")
        val before = zip.readBytes()
        val append = ZipArchiveAppend(ZipArchiveRewrite({ 0L }, {}, UnexpectedLeftoverDiscarder, Dispatchers.IO), Dispatchers.IO)

        val result = add(setOf(localFile("a.txt", "new").path), zip, resolver = answering(ConflictChoice.PROCEED), append = append)

        assertEquals(IoResult.ItemFailed(FailureReason.NotEnoughSpace(zip.length() + 3, 0)), result)
        assertArrayEquals(before, zip.readBytes())
    }

    @Test
    fun `빗금과 역슬래시만 다른 기존 항목은 다른 자리라 묻지 않고 그대로 둔다`() {
        val zip = zipOf("a.zip", "a\\b.txt", "keep.txt")
        localFile("a/b.txt", "new")

        val result = add(setOf(File(local, "a").path), zip)

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("a\\b.txt" to "a\\b.txt", "keep.txt" to "keep.txt", "a/" to "", "a/b.txt" to "new"), contentsOf(zip))
    }

    @Test
    fun `이름에 역슬래시가 든 항목을 이어 써도 빗금으로 같은 이름의 기존 항목을 그대로 둔다`() {
        val zip = zipOf("a.zip", "a/b.txt")
        val source = localFile("new.txt", "new")
        val tracker = ByteProgressTracker(3, totalFileCount = 1, onProgress = {})

        appendToZip(zip, password = null) { zos -> writeZipSource(zos, "a\\b.txt", ArchiveSource.Regular("a\\b.txt", source, 3), encrypt = false, tracker) }

        assertEquals(mapOf("a/b.txt" to "a/b.txt", "a\\b.txt" to "new"), contentsOf(zip))
    }

    @Test
    fun `하나뿐인 항목을 덮어써도 새 항목만 남는다`() {
        val zip = zipOf("a.zip", "a.txt")

        val result = add(setOf(localFile("a.txt", "new").path), zip, resolver = answering(ConflictChoice.PROCEED))

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("a.txt" to "new"), contentsOf(zip))
    }

    @Test
    fun `경로가 다시 열 수 있는 한도를 넘는 항목은 추가하지 않고 실패하고, 한도까지는 추가한다`() {
        val zip = zipOf("a.zip", "a.txt")
        val before = zip.readBytes()
        val source = localFile("new.txt", "new").path
        val longestFolder = "n".repeat(ZIP_ENTRY_PATH_LIMIT_BYTES - "/new.txt".length)

        val tooLong = add(setOf(source), zip, folderNames = listOf(longestFolder + "n"))

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong("${longestFolder}n/new.txt", ZIP_ENTRY_PATH_LIMIT_BYTES)), tooLong)
        assertArrayEquals(before, zip.readBytes())

        assertEquals(IoResult.Done, add(setOf(source), zip, folderNames = listOf(longestFolder)))
        assertEquals(mapOf("a.txt" to "a.txt", "$longestFolder/new.txt" to "new"), contentsOf(zip))
    }

    @Test
    fun `빈 ZIP에도 추가한다`() {
        val zip = zipOf("a.zip")

        val result = add(setOf(localFile("new.txt", "new").path), zip)

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("new.txt" to "new"), contentsOf(zip))
    }

    @Test
    fun `항목의 범위를 정할 수 없는 ZIP은 덮어쓰면 원본을 그대로 두고 실패하지만, 추가만 하면 추가한다`() {
        val zip = zipOf("a.zip", "a.txt", "b.txt").also(::breakFirstLocalHeader)
        val before = zip.readBytes()

        val overwritten = add(setOf(localFile("b.txt", "new").path), zip, resolver = answering(ConflictChoice.PROCEED))

        assertEquals(IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")), overwritten)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), archives.list()!!.toList())

        assertEquals(IoResult.Done, add(setOf(localFile("new.txt", "new").path), zip))
        assertEquals(listOf("a.txt", "b.txt", "new.txt"), ZipFile(zip).use { zf -> zf.fileHeaders.map { it.fileName } })
    }

    @Test
    fun `목록이 추가한 항목보다 많이 줄어도 옛 목록을 남기지 않아 모든 항목이 열린다`() {
        val names = List(20) { "f$it.txt" }
        val zip = zipOf("a.zip", *names.toTypedArray()).also(::addZip64InfoToListing)
        val before = zip.length()

        val result = add(setOf(localFile("new.txt", "new").path), zip)

        assertEquals(IoResult.Done, result)
        assertEquals(names.associateWith { it } + ("new.txt" to "new"), contentsOf(zip))
        assertTrue(zip.length() < before)
    }

    private fun addZip64InfoToListing(zip: File) {
        val old = ByteBuffer.wrap(zip.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val end = old.capacity() - END_RECORD_BYTES
        val listingStart = old.getInt(end + 16)
        val new = ByteBuffer.allocate(old.capacity() + old.getShort(end + 10) * ZIP64_INFO_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        new.put(old.array(), 0, listingStart)
        var entry = listingStart
        while (entry < end) {
            val nameLength = old.getShort(entry + 28).toInt()
            val start = new.position()
            new.put(old.array(), entry, LISTING_ENTRY_BYTES + nameLength)
            new.putInt(start + 20, -1).putInt(start + 24, -1).putShort(start + 30, ZIP64_INFO_BYTES.toShort()).putInt(start + 42, -1)
            new.putShort(1).putShort(24).putLong(old.getInt(entry + 24).toLong()).putLong(old.getInt(entry + 20).toLong()).putLong(old.getInt(entry + 42).toLong())
            entry += LISTING_ENTRY_BYTES + nameLength
        }
        val newEnd = new.position()
        new.put(old.array(), end, END_RECORD_BYTES).putInt(newEnd + 12, newEnd - listingStart)
        zip.writeBytes(new.array())
        assertEquals(old.getShort(end + 10).toInt(), contentsOf(zip).size)
    }

    @Test
    fun `이름이 역슬래시로 끝나는 파일은 비밀번호가 있어도 담지 않고 알리며 나머지는 추가한다`() {
        assumeFalse(System.getProperty("os.name").startsWith("Windows"))
        val zip = File(archives, "a.zip")
        ZipFile(zip, "pw".toCharArray()).use { it.addFile(localFile("secret.txt", "secret"), aes()) }

        val result = add(setOf(localFile("x\\", "TOPSECRET").path, localFile("new.txt", "new").path), zip, passwords = ArchivePasswordProvider { _, _ -> ArchivePassword("pw") })

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("x\\", FailureReason.FileNameEndsWithBackslash))), result)
        assertEquals(mapOf("secret.txt" to "secret", "new.txt" to "new"), contentsOf(zip, "pw"))
    }

    @Test
    fun `이름이 역슬래시로 끝나는 기존 파일은 같은 이름의 새 폴더와 종류가 다르다고 판정한다`() {
        val zip = zipOf("a.zip", "x\\")
        val asked = mutableListOf<WriteConflict>()

        ZipFile(zip).use { zf ->
            runBlocking { appendPlanOf(listOf(ArchiveSource.Folder("x\\")), zf.fileHeaders, ArchiveFolderPath.ROOT, "a.zip") { asked += it; ConflictChoice.SKIP } }
        }

        assertEquals(listOf(WriteConflict("x\\", "a.zip", WriteConflictKind.TypeMismatch)), asked)
    }

    @Test
    fun `덮어쓸지 묻는 동안 압축 파일이 바뀌면 읽는 동안 바뀌었다고 알리고 바뀐 압축 파일을 그대로 둔다`() {
        val zip = zipOf("a.zip", "a.txt")
        val changingArchive = WriteConflictResolver { zipOf("a.zip", "other.txt", "a.txt"); ConflictChoice.PROCEED }

        val result = add(setOf(localFile("a.txt", "new").path), zip, resolver = changingArchive)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveChangedWhileReading("a.zip")), result)
        assertEquals(mapOf("other.txt" to "other.txt", "a.txt" to "a.txt"), contentsOf(zip))
        assertEquals(listOf("a.zip"), archives.list()!!.toList())
    }

    private fun breakFirstLocalHeader(zip: File) = RandomAccessFile(zip, "rw").use { it.write(0) }

    private fun add(
        sources: Set<String>,
        zip: File,
        folderNames: List<String> = emptyList(),
        resolver: WriteConflictResolver = UnexpectedConflictResolver,
        passwords: ArchivePasswordProvider = UnexpectedPasswordProvider,
        onProgress: ProgressListener = ProgressListener {},
        append: ZipArchiveAppend = appendOf(),
    ): IoResult<Unit> = runBlocking { append.addFiles(sources, zip.path, ArchiveFolderPath(folderNames), resolver, passwords, onProgress) }

    private fun appendOf() = ZipArchiveAppend(ZipArchiveRewrite({ Long.MAX_VALUE }, {}, UnexpectedLeftoverDiscarder, Dispatchers.IO), Dispatchers.IO)

    private fun answering(choice: ConflictChoice, asked: MutableList<WriteConflict> = mutableListOf()) = WriteConflictResolver { conflict ->
        asked += conflict
        if (conflict.kind is WriteConflictKind.Proceedable) choice else ConflictChoice.SKIP
    }

    private fun localFile(path: String, text: String): File =
        File(local, path).apply { parentFile!!.mkdirs(); writeText(text) }

    private fun zipOf(name: String, vararg entryNames: String): File =
        File(archives, name).also { file ->
            ZipOutputStream(file.outputStream()).use { zos ->
                entryNames.forEach { entryName ->
                    zos.putNextEntry(ZipEntry(entryName))
                    zos.write(entryName.toByteArray())
                    zos.closeEntry()
                }
            }
        }

    private fun contentsOf(zip: File, password: String? = null): Map<String, String> =
        ZipFile(zip, password?.toCharArray()).use { zf ->
            zf.fileHeaders.associate { header ->
                header.fileName to if (header.isDirectory) "" else zf.getInputStream(header).use { String(it.readBytes()) }
            }
        }

    private fun aes() = ZipParameters().apply {
        isEncryptFiles = true
        encryptionMethod = EncryptionMethod.AES
        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
    }
}

private const val LISTING_ENTRY_BYTES = 46
private const val ZIP64_INFO_BYTES = 28
