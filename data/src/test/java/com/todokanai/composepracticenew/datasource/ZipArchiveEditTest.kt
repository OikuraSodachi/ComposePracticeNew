package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.model.toNonEmptySetOrNull
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class ZipArchiveEditTest {

    private val dir: File = Files.createTempDirectory("zip-edit-test").toFile()

    private val edit = ZipArchiveEdit(ZipArchiveRewrite({ Long.MAX_VALUE }, {}, UnexpectedLeftoverDiscarder, Dispatchers.IO), Dispatchers.IO)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `안쪽 폴더의 파일 이름을 바꾸고 내용과 다른 항목은 그대로 둔다`() {
        val zip = zipOf("dir/a.txt" to "A", "dir/b.txt" to "B", "top.txt" to "T")

        val result = rename(zip, listOf("dir"), ArchiveEntryKey.Item(0), "c.txt")

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("dir/c.txt" to "A", "dir/b.txt" to "B", "top.txt" to "T"), contentsOf(zip))
        assertEquals(listOf("a.zip"), dir.list()!!.toList())
    }

    @Test
    fun `U+FFFD가 든 이름의 항목이 있어도 고치고 그 이름과 내용을 그대로 둔다`() {
        val zip = javaZipOf("a\uFFFD.txt" to "A", "b.txt" to "B", "c.txt" to "C")

        assertEquals(IoResult.Done, rename(zip, emptyList(), ArchiveEntryKey.Item(1), "new\uFFFD.txt"))
        assertEquals(IoResult.Done, delete(zip, emptyList(), setOf(ArchiveEntryKey.Item(2))))

        assertEquals(mapOf("a\uFFFD.txt" to "A", "new\uFFFD.txt" to "B"), contentsOf(zip))
    }

    @Test
    fun `폴더 이름을 바꾸면 아래 항목이 모두 옮겨진다`() {
        val zip = zipOf("dir/x.txt" to "X", "dir/sub/y.txt" to "Y", "other.txt" to "O")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("dir"), "new")

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("new/x.txt" to "X", "new/sub/y.txt" to "Y", "other.txt" to "O"), contentsOf(zip))
    }

    @Test
    fun `덮어쓰면 같은 이름의 기존 파일을 지우고 바꾼다`() {
        val zip = zipOf("a.txt" to "A", "b.txt" to "B")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Item(0), "b.txt", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("b.txt" to "A"), contentsOf(zip))
    }

    @Test
    fun `두 폴더 모두 폴더 항목이 있어도 합치고 같은 이름의 폴더 항목을 하나만 남긴다`() {
        val zip = zipOf("x/" to "", "x/1.txt" to "1", "x/sub/" to "", "x/sub/a.txt" to "A", "y/" to "", "y/2.txt" to "2", "y/sub/" to "")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("y/", "y/1.txt", "y/2.txt", "y/sub/", "y/sub/a.txt"), namesOf(zip).sorted())
        assertEquals(mapOf("y/1.txt" to "1", "y/2.txt" to "2", "y/sub/a.txt" to "A"), contentsOf(zip))
    }

    @Test
    fun `합치는 폴더 항목에 내용이 있으면 지우지 않고 새 이름으로 옮긴다`() {
        val zip = javaZipOf("x/" to "content", "x/1.txt" to "1", "y/" to "")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("y/", "y/", "y/1.txt"), namesOf(zip).sorted())
        assertEquals(listOf(0L, 7L), ZipFile(zip).use { zf -> zf.fileHeaders.filter { it.fileName == "y/" }.map { it.uncompressedSize }.sorted() })
    }

    @Test
    fun `합칠 폴더 위의 폴더 항목은 아래를 합친 뒤 새 이름으로 바꾼다`() {
        val zip = zipOf("x/" to "", "x/sub/" to "", "x/sub/1.txt" to "1", "x/sub/deep/" to "", "y/sub/" to "")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("y/", "y/sub/", "y/sub/1.txt", "y/sub/deep/"), namesOf(zip).sorted())
        assertEquals(mapOf("y/sub/1.txt" to "1"), contentsOf(zip))
    }

    @Test
    fun `이름이 겹치는 폴더 항목의 앞부분인 파일이 있어도 합친다`() {
        val zip = zipOf("x/" to "", "x/s" to "S", "x/sub/" to "", "x/sub/a.txt" to "A", "y/" to "", "y/sub/" to "")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("y/", "y/s", "y/sub/", "y/sub/a.txt"), namesOf(zip).sorted())
        assertEquals(mapOf("y/s" to "S", "y/sub/a.txt" to "A"), contentsOf(zip))
    }

    @Test
    fun `합칠 폴더 항목보다 얕은 자리에 그 이름의 앞부분인 파일이 있어도 합친다`() {
        val zip = zipOf("x/" to "", "x/s" to "S", "x/sub/" to "", "x/sub/deep/" to "", "x/sub/deep/a.txt" to "A", "y/" to "", "y/sub/deep/" to "")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("y/", "y/s", "y/sub/", "y/sub/deep/", "y/sub/deep/a.txt"), namesOf(zip).sorted())
        assertEquals(mapOf("y/s" to "S", "y/sub/deep/a.txt" to "A"), contentsOf(zip))
    }

    @Test
    fun `암호화된 항목도 비밀번호 없이 이름을 바꾸고 같은 비밀번호로 풀린다`() {
        val zip = File(dir, "a.zip")
        ZipFile(zip, PASSWORD.toCharArray()).use { zf ->
            zf.addStream("secret".byteInputStream(), ZipParameters().apply {
                fileNameInZip = "s.txt"
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            })
        }

        val result = rename(zip, emptyList(), ArchiveEntryKey.Item(0), "t.txt")

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("t.txt" to "secret"), contentsOf(zip, PASSWORD))
    }

    @Test
    fun `고른 뒤 목록이 바뀌었으면 압축 파일을 바꾸지 않고 실패한다`() {
        val zip = zipOf("a.txt" to "A")
        val before = zip.readBytes()

        val result = runBlocking { edit.rename(ArchiveEntryTarget(zip.path, ArchiveListingId("old"), ArchiveFolderPath.ROOT, ArchiveEntryKey.Item(0)), "b.txt", OnNameTaken.FAIL) {} }

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveChangedSinceViewed("a.zip")), result)
        assertArrayEquals(before, zip.readBytes())
    }

    @Test
    fun `고칠 수 없는 이름의 압축 파일은 열지 않고 실패한다`() {
        val result = runBlocking { edit.rename(ArchiveEntryTarget(File(dir, "a.rar").path, ArchiveListingId("x"), ArchiveFolderPath.ROOT, ArchiveEntryKey.Item(0)), "b", OnNameTaken.FAIL) {} }

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveNotModifiable("a.rar")), result)
    }

    @Test
    fun `고른 파일과 폴더를 지우고 다른 항목은 내용 그대로 둔다`() {
        val zip = zipOf("dir/" to "", "dir/x.txt" to "X", "dir/sub/y.txt" to "Y", "a.txt" to "A", "b.txt" to "B")

        val result = delete(zip, emptyList(), setOf(ArchiveEntryKey.Folder("dir"), ArchiveEntryKey.Item(3)))

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("b.txt"), namesOf(zip))
        assertEquals(mapOf("b.txt" to "B"), contentsOf(zip))
        assertEquals(listOf("a.zip"), dir.list()!!.toList())
    }

    @Test
    fun `암호화된 항목이 남아도 비밀번호 없이 지우고 남은 항목은 같은 비밀번호로 풀린다`() {
        val zip = File(dir, "a.zip")
        ZipFile(zip, PASSWORD.toCharArray()).use { zf ->
            listOf("s.txt" to "secret", "t.txt" to "gone").forEach { (name, content) ->
                zf.addStream(content.byteInputStream(), ZipParameters().apply {
                    fileNameInZip = name
                    isEncryptFiles = true
                    encryptionMethod = EncryptionMethod.AES
                    aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                })
            }
        }

        val result = delete(zip, emptyList(), setOf(ArchiveEntryKey.Item(1)))

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("s.txt" to "secret"), contentsOf(zip, PASSWORD))
    }

    @Test
    fun `지우기 전에 목록이 바뀌었으면 압축 파일을 바꾸지 않고 실패한다`() {
        val zip = zipOf("a.txt" to "A")
        val before = zip.readBytes()

        val result = runBlocking { edit.delete(ArchiveEntrySelection(zip.path, ArchiveListingId("old"), ArchiveFolderPath.ROOT, setOf(ArchiveEntryKey.Item(0)).toNonEmptySetOrNull()!!)) {} }

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveChangedSinceViewed("a.zip")), result)
        assertArrayEquals(before, zip.readBytes())
    }

    @Test
    fun `고른 파일과 폴더를 다른 폴더로 옮기고 내용은 그대로 둔다`() {
        val zip = zipOf("x/" to "", "x/y.txt" to "Y", "a.txt" to "A", "dir/" to "", "b.txt" to "B")

        val result = move(zip, emptyList(), setOf(ArchiveEntryKey.Folder("x"), ArchiveEntryKey.Item(2)), listOf("dir"))

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("dir/", "dir/a.txt", "dir/x/", "dir/x/y.txt", "b.txt").sorted(), namesOf(zip).sorted())
        assertEquals(mapOf("dir/x/y.txt" to "Y", "dir/a.txt" to "A", "b.txt" to "B"), contentsOf(zip))
    }

    @Test
    fun `옮길 자리의 같은 이름 파일은 묻고 덮어쓰면 옮긴 파일로 바뀐다`() {
        val zip = zipOf("a.txt" to "new", "dir/a.txt" to "old")
        val asked = mutableListOf<WriteConflict>()

        val result = move(zip, emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir")) { asked += it; ConflictChoice.PROCEED }

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(WriteConflict("a.txt", "a.zip/dir", WriteConflictKind.File)), asked)
        assertEquals(mapOf("dir/a.txt" to "new"), contentsOf(zip))
    }

    @Test
    fun `모두 건너뛰면 압축 파일을 다시 쓰지 않는다`() {
        val zip = zipOf("a.txt" to "new", "dir/a.txt" to "old")
        val before = zip.readBytes()

        val result = move(zip, emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir")) { ConflictChoice.SKIP }

        assertEquals(IoResult.Done, result)
        assertArrayEquals(before, zip.readBytes())
    }

    @Test
    fun `같은 이름으로 겹친 폴더를 위로 옮겨도 항목마다 제 내용을 갖는다`() {
        listOf(
            listOf("a/a/a/f" to "DEEP", "a/a/f" to "SHALLOW"),
            listOf("a/a/f" to "SHALLOW", "a/a/a/f" to "DEEP"),
            listOf("a/" to "", "a/a/" to "", "a/a/a/" to "", "a/a/a/f" to "DEEP", "a/a/f" to "SHALLOW"),
        ).forEach { entries ->
            val zip = zipOf(*entries.toTypedArray())

            val result = move(zip, listOf("a"), setOf(ArchiveEntryKey.Folder("a")), emptyList())

            assertEquals(IoResult.Done, result)
            assertEquals(mapOf("a/a/f" to "DEEP", "a/f" to "SHALLOW"), contentsOf(zip))
            assertEquals(namesOf(zip).distinct(), namesOf(zip))
        }
    }

    @Test
    fun `이름이 같은 항목 중 고른 것만 지운다`() {
        val zip = zipWithDuplicateName("a.txt", "first", "second")

        val result = delete(zip, emptyList(), setOf(ArchiveEntryKey.Item(0)))

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("a.txt" to "second"), contentsOf(zip))
    }

    @Test
    fun `모든 항목을 지우면 빈 압축 파일이 남는다`() {
        val zip = zipOf("a.txt" to "A", "b.txt" to "B")

        val result = delete(zip, emptyList(), setOf(ArchiveEntryKey.Item(0), ArchiveEntryKey.Item(1)))

        assertEquals(IoResult.Done, result)
        assertEquals(emptyList<String>(), namesOf(zip))
        java.util.zip.ZipFile(zip).use { assertEquals(0, it.size()) }
    }

    @Test
    fun `다른 도구가 만든 압축 파일도 고친 뒤 표준 ZIP으로 읽힌다`() {
        val zip = javaZipOf("dir/a.txt" to "A", "b.txt" to "B")

        val result = rename(zip, listOf("dir"), ArchiveEntryKey.Item(0), "새 이름.txt")

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("dir/새 이름.txt" to "A", "b.txt" to "B"), javaContentsOf(zip))
    }

    @Test
    fun `ZipCrypto로 암호화된 항목도 비밀번호 없이 옮기고 같은 비밀번호로 풀린다`() {
        val zip = File(dir, "a.zip")
        ZipFile(zip, PASSWORD.toCharArray()).use { zf ->
            zf.addStream("secret".byteInputStream(), ZipParameters().apply {
                fileNameInZip = "s.txt"
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.ZIP_STANDARD
            })
        }

        val result = rename(zip, emptyList(), ArchiveEntryKey.Item(0), "longer-name.txt")

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("longer-name.txt" to "secret"), contentsOf(zip, PASSWORD))
    }

    @Test
    fun `항목 수가 ZIP64 한도를 넘는 압축 파일도 고친다`() {
        val zip = File(dir, "a.zip")
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            repeat(ZIP64_ENTRY_COUNT) { out.putNextEntry(ZipEntry("d/$it")); out.write(it and 0x7F); out.closeEntry() }
        }

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("d"), "moved")

        assertEquals(IoResult.Done, result)
        java.util.zip.ZipFile(zip).use { zf ->
            val last = ZIP64_ENTRY_COUNT - 1
            assertEquals(ZIP64_ENTRY_COUNT, zf.size())
            assertEquals(last and 0x7F, zf.getInputStream(zf.getEntry("moved/$last")).use { it.read() })
        }
    }

    @Test
    fun `항목이 가리키는 자리에 항목 헤더가 없으면 바꾸지 않고 실패한다`() {
        val zip = zipOf("a.txt" to "A", "b.txt" to "B")
        zip.writeBytes(zip.readBytes().also { it[0] = 0 })
        val before = zip.readBytes()

        val result = rename(zip, emptyList(), ArchiveEntryKey.Item(1), "c.txt")

        assertEquals(IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")), result)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), dir.list()!!.toList())
    }

    @Test
    fun `두 항목이 같은 자리를 가리키면 바꾸지 않고 실패한다`() {
        val zip = zipOf("a.txt" to "A", "b.txt" to "B")
        val bytes = zip.readBytes()
        val secondHeader = centralHeaderOffsetsOf(bytes)[1]
        repeat(4) { bytes[secondHeader + LOCAL_OFFSET_IN_CENTRAL_HEADER + it] = 0 }
        zip.writeBytes(bytes)

        val result = delete(zip, emptyList(), setOf(ArchiveEntryKey.Item(0)), UNREAD_LISTING)

        assertEquals(IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")), result)
        assertArrayEquals(bytes, zip.readBytes())
    }

    @Test
    fun `다른 항목의 데이터 안에서 시작하는 항목이 있으면 어느 항목을 고치든 바꾸지 않고 실패한다`() {
        val edits = listOf<(File) -> IoResult<Unit>>(
            { delete(it, emptyList(), setOf(ArchiveEntryKey.Item(1)), UNREAD_LISTING) },
            { rename(it, emptyList(), ArchiveEntryKey.Item(1), "longer-name.txt", listing = UNREAD_LISTING) },
            { delete(it, emptyList(), setOf(ArchiveEntryKey.Item(0)), UNREAD_LISTING) },
        )

        edits.forEach { editZip ->
            val zip = zipWithEntryInsideData()
            val before = zip.readBytes()

            val result = editZip(zip)

            assertEquals(IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")), result)
            assertArrayEquals(before, zip.readBytes())
            assertEquals(listOf("a.zip"), dir.list()!!.toList())
        }
    }

    @Test
    fun `마지막 항목의 데이터가 목록 자리를 넘는다고 적혀 있으면 바꾸지 않고 실패한다`() {
        val zip = zipOf("a.txt" to "A", "b.txt" to "B")
        val bytes = zip.readBytes()
        bytes[centralHeaderOffsetsOf(bytes)[1] + COMPRESSED_SIZE_IN_CENTRAL_HEADER + 1] = 1
        zip.writeBytes(bytes)

        val result = rename(zip, emptyList(), ArchiveEntryKey.Item(0), "c.txt")

        assertEquals(IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")), result)
        assertArrayEquals(bytes, zip.readBytes())
    }

    @Test
    fun `길어진 이름의 몫까지 공간이 없으면 바꾸지 않고 실패한다`() {
        val zip = zipOf("d/a.txt" to "A", "d/b.txt" to "B", "top.txt" to "T")
        val before = zip.readBytes()
        val needed = zip.length() + 2 * 2 * ("가나".toByteArray().size - "d".length)
        val target = ArchiveEntryTarget(zip.path, listingOf(zip), ArchiveFolderPath.ROOT, ArchiveEntryKey.Folder("d"))

        val failed = runBlocking { editWithFreeSpace(needed - 1).rename(target, "가나", OnNameTaken.FAIL) {} }

        assertEquals(IoResult.ItemFailed(FailureReason.NotEnoughSpace(needed, needed - 1)), failed)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), dir.list()!!.toList())

        assertEquals(IoResult.Done, runBlocking { editWithFreeSpace(needed).rename(target, "가나", OnNameTaken.FAIL) {} })
        assertEquals(needed, zip.length())
    }

    @Test
    fun `지우기는 원본 크기만큼의 공간이 있으면 된다`() {
        val zip = zipOf("a.txt" to "A", "b.txt" to "B")
        val selection = ArchiveEntrySelection(zip.path, listingOf(zip), ArchiveFolderPath.ROOT, setOf(ArchiveEntryKey.Item(0)).toNonEmptySetOrNull()!!)

        assertEquals(IoResult.Done, runBlocking { editWithFreeSpace(zip.length()).delete(selection) {} })
    }

    @Test
    fun `항목 수가 ZIP64 한도에 이르면 끝 레코드만 필요한 공간에 더한다`() {
        fun requiredFor(count: Int) = maxEditedZipBytes(1_000, List(count) { entryInfo("a") }, ZipEditPlan(List(count) { ZipEntryEdit.Keep }))

        assertEquals(1_000L, requiredFor(65_534))
        assertEquals(1_000L + 76, requiredFor(65_535))
    }

    @Test
    fun `사본이 4GB를 넘을 수 있으면 항목마다 늘어나는 ZIP64 정보까지 필요한 공간으로 잡는다`() {
        val infos = listOf(entryInfo("a.txt"), entryInfo("b.txt"))
        val plan = ZipEditPlan(listOf(ZipEntryEdit.Rename("ab.txt"), ZipEntryEdit.Keep))

        assertEquals(ZIP64_SIZE_LIMIT - 1, maxEditedZipBytes(ZIP64_SIZE_LIMIT - 3, infos, plan))
        assertEquals(ZIP64_SIZE_LIMIT + 2 * 32 + 76, maxEditedZipBytes(ZIP64_SIZE_LIMIT - 2, infos, plan))
        assertEquals(1_000L + 2 + 2 * 32 + 76, maxEditedZipBytes(1_000, listOf(infos[0].copy(sizeBytes = ZIP64_SIZE_LIMIT), infos[1]), plan))
    }

    @Test
    fun `고치는 동안 진행을 보고하고 취소하면 원래 압축 파일만 남긴다`() {
        val content = ByteArray(LARGE_CONTENT_BYTES).also { Random(1).nextBytes(it) }
        val zip = File(dir, "a.zip")
        ZipFile(zip).use { zf -> zf.addStream(content.inputStream(), ZipParameters().apply { fileNameInZip = "a.bin" }) }
        val before = zip.readBytes()
        val target = ArchiveEntryTarget(zip.path, listingOf(zip), ArchiveFolderPath.ROOT, ArchiveEntryKey.Item(0))

        assertThrows(CancellationException::class.java) {
            runBlocking {
                edit.rename(target, "b.bin", OnNameTaken.FAIL) { phase -> if (phase is ProgressPhase.Bytes && phase.writtenBytes in 1 until before.size) throw CancellationException() }
            }
        }

        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), dir.list()!!.toList())
    }

    @Test
    fun `지운 항목의 바이트는 넘어간 바이트로 알린다`() {
        val zip = zipOf("a.txt" to "A".repeat(100), "b.txt" to "B")
        val removedBytes = ZipFile(zip).use { zf -> zf.getFileHeader("b.txt").offsetLocalHeader }
        val progress = mutableListOf<ProgressPhase.Bytes>()
        val selection = ArchiveEntrySelection<ArchiveEntryKey>(zip.path, listingOf(zip), ArchiveFolderPath.ROOT, setOf(ArchiveEntryKey.Item(0)).toNonEmptySetOrNull()!!)

        val result = runBlocking { edit.delete(selection) { phase -> if (phase is ProgressPhase.Bytes) progress += phase } }

        assertEquals(IoResult.Done, result)
        assertEquals(removedBytes, progress.last().passedOverBytes)
    }

    @Test
    fun `목록을 다 읽지 못하는 ZIP은 바꾸지 않고 실패한다`() {
        val zip = zipWithEndRecordCount(File(dir, "a.zip"), listOf("a.txt", "b.txt", "c.txt"), count = 2)
        val before = zip.readBytes()

        val result = delete(zip, emptyList(), setOf(ArchiveEntryKey.Item(0)))

        assertEquals(IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")), result)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), dir.list()!!.toList())
    }

    private fun editWithFreeSpace(free: Long) = ZipArchiveEdit(ZipArchiveRewrite({ free }, {}, UnexpectedLeftoverDiscarder, Dispatchers.IO), Dispatchers.IO)

    private fun centralHeaderOffsetsOf(bytes: ByteArray): List<Int> = signatureOffsetsOf(bytes, 1, 2)

    private fun localHeaderOffsetsOf(bytes: ByteArray): List<Int> = signatureOffsetsOf(bytes, 3, 4)

    private fun signatureOffsetsOf(bytes: ByteArray, third: Byte, fourth: Byte): List<Int> =
        (0..bytes.size - 4).filter { bytes[it] == 0x50.toByte() && bytes[it + 1] == 0x4B.toByte() && bytes[it + 2] == third && bytes[it + 3] == fourth }

    private fun zipWithEntryInsideData(): File {
        val inner = javaZipOf("b.txt" to "B").readBytes().let { it.copyOf(centralHeaderOffsetsOf(it).single()) }
        val outer = ZipEntry("a.bin").apply {
            method = ZipEntry.STORED
            size = inner.size.toLong()
            crc = CRC32().apply { update(inner) }.value
        }
        val zip = File(dir, "a.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(outer)
            out.write(inner)
            out.closeEntry()
            out.putNextEntry(ZipEntry("b.txt"))
            out.write("B".toByteArray())
            out.closeEntry()
        }
        val bytes = zip.readBytes()
        val offsetField = centralHeaderOffsetsOf(bytes)[1] + LOCAL_OFFSET_IN_CENTRAL_HEADER
        val innerHeader = localHeaderOffsetsOf(bytes)[1]
        repeat(4) { bytes[offsetField + it] = (innerHeader shr (8 * it)).toByte() }
        return zip.also { it.writeBytes(bytes) }
    }

    private fun zipWithDuplicateName(name: String, first: String, second: String): File {
        val placeholder = name.dropLast(1) + "?"
        val zip = javaZipOf(name to first, placeholder to second)
        val replaced = String(zip.readBytes(), Charsets.ISO_8859_1).replace(placeholder, name)
        return zip.also { it.writeBytes(replaced.toByteArray(Charsets.ISO_8859_1)) }
    }

    private fun javaZipOf(vararg entries: Pair<String, String>): File =
        File(dir, "a.zip").also { file ->
            ZipOutputStream(file.outputStream()).use { out ->
                entries.forEach { (name, content) -> out.putNextEntry(ZipEntry(name)); out.write(content.toByteArray()); out.closeEntry() }
            }
        }

    private fun javaContentsOf(zip: File): Map<String, String> =
        java.util.zip.ZipFile(zip).use { zf -> zf.entries().toList().associate { it.name to zf.getInputStream(it).use { input -> String(input.readBytes()) } } }

    private fun move(
        zip: File,
        folderNames: List<String>,
        keys: Set<ArchiveEntryKey.Placed>,
        destination: List<String>,
        resolveConflict: WriteConflictResolver = WriteConflictResolver { throw AssertionError("묻지 않아야 함: $it") },
    ): IoResult<Unit> = runBlocking { edit.move(ArchiveEntrySelection(zip.path, listingOf(zip), ArchiveFolderPath(folderNames), keys.toNonEmptySetOrNull()!!), ArchiveFolderPath(destination), resolveConflict) {} }

    private fun delete(zip: File, folderNames: List<String>, keys: Set<ArchiveEntryKey>, listing: ArchiveListingId = listingOf(zip)): IoResult<Unit> =
        runBlocking { edit.delete(ArchiveEntrySelection(zip.path, listing, ArchiveFolderPath(folderNames), keys.toNonEmptySetOrNull()!!)) {} }

    private fun listingOf(zip: File): ArchiveListingId =
        ZipFile(zip).apply { charset = Charsets.UTF_8 }.use { zf -> listingIdOf(zf.fileHeaders.map(::zipEntryInfoOf)) }

    private fun rename(zip: File, folderNames: List<String>, key: ArchiveEntryKey.Placed, newName: String, onNameTaken: OnNameTaken = OnNameTaken.FAIL, listing: ArchiveListingId = listingOf(zip)): IoResult<Unit> {
        return runBlocking { edit.rename(ArchiveEntryTarget(zip.path, listing, ArchiveFolderPath(folderNames), key), newName, onNameTaken) {} }
    }

    private fun zipOf(vararg entries: Pair<String, String>): File =
        File(dir, "a.zip").also { file ->
            file.delete()
            ZipFile(file).use { zf ->
                entries.forEach { (name, content) -> zf.addStream(content.byteInputStream(), ZipParameters().apply { fileNameInZip = name }) }
            }
        }

    private fun namesOf(zip: File): List<String> = ZipFile(zip).use { zf -> zf.fileHeaders.map { it.fileName } }

    private fun contentsOf(zip: File, password: String? = null): Map<String, String> =
        ZipFile(zip, password?.toCharArray()).use { zf ->
            zf.fileHeaders.filter { !it.isDirectory }.associate { header -> header.fileName to zf.getInputStream(header).use { String(it.readBytes()) } }
        }

    private companion object {
        val UNREAD_LISTING = listingIdOf(emptyList())
        const val PASSWORD = "pw"
        const val ZIP64_ENTRY_COUNT = 66_000
        const val ZIP64_SIZE_LIMIT = 0xFFFF_FFFFL
        const val LARGE_CONTENT_BYTES = 4 * 1024 * 1024
        const val COMPRESSED_SIZE_IN_CENTRAL_HEADER = 20
        const val LOCAL_OFFSET_IN_CENTRAL_HEADER = 42
    }
}
