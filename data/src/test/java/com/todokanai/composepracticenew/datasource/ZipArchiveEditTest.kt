package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ZipArchiveEditTest {

    private val dir: File = Files.createTempDirectory("zip-edit-test").toFile()

    private val edit = ZipArchiveEdit(ZipArchiveRewrite({ Long.MAX_VALUE }, {}, UnexpectedLeftoverDiscarder))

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
    fun `폴더 이름을 바꾸면 아래 항목이 모두 옮겨진다`() {
        val zip = zipOf("dir/x.txt" to "X", "dir/sub/y.txt" to "Y", "other.txt" to "O")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("dir"), "new")

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("new/x.txt" to "X", "new/sub/y.txt" to "Y", "other.txt" to "O"), contentsOf(zip))
    }

    @Test
    fun `덮어쓰면 같은 이름의 기존 파일을 지우고 바꾼다`() {
        val zip = zipOf("a.txt" to "A", "b.txt" to "B")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Item(0), "b.txt", overwrite = true)

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("b.txt" to "A"), contentsOf(zip))
    }

    @Test
    fun `두 폴더 모두 폴더 항목이 있어도 합치고 같은 이름의 폴더 항목을 하나만 남긴다`() {
        val zip = zipOf("x/" to "", "x/1.txt" to "1", "x/sub/" to "", "x/sub/a.txt" to "A", "y/" to "", "y/2.txt" to "2", "y/sub/" to "")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("y/", "y/1.txt", "y/2.txt", "y/sub/", "y/sub/a.txt"), namesOf(zip).sorted())
        assertEquals(mapOf("y/1.txt" to "1", "y/2.txt" to "2", "y/sub/a.txt" to "A"), contentsOf(zip))
    }

    @Test
    fun `합칠 폴더 위의 폴더 항목은 아래를 합친 뒤 새 이름으로 바꾼다`() {
        val zip = zipOf("x/" to "", "x/sub/" to "", "x/sub/1.txt" to "1", "x/sub/deep/" to "", "y/sub/" to "")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("y/", "y/sub/", "y/sub/1.txt", "y/sub/deep/"), namesOf(zip).sorted())
        assertEquals(mapOf("y/sub/1.txt" to "1"), contentsOf(zip))
    }

    @Test
    fun `이름이 겹치는 폴더 항목의 앞부분인 파일이 있어도 합친다`() {
        val zip = zipOf("x/" to "", "x/s" to "S", "x/sub/" to "", "x/sub/a.txt" to "A", "y/" to "", "y/sub/" to "")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("y/", "y/s", "y/sub/", "y/sub/a.txt"), namesOf(zip).sorted())
        assertEquals(mapOf("y/s" to "S", "y/sub/a.txt" to "A"), contentsOf(zip))
    }

    @Test
    fun `합칠 폴더 항목보다 얕은 자리에 그 이름의 앞부분인 파일이 있어도 합친다`() {
        val zip = zipOf("x/" to "", "x/s" to "S", "x/sub/" to "", "x/sub/deep/" to "", "x/sub/deep/a.txt" to "A", "y/" to "", "y/sub/deep/" to "")

        val result = rename(zip, emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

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

        val result = runBlocking { edit.rename(ArchiveEntryTarget(zip.path, ArchiveListingId("old"), emptyList(), ArchiveEntryKey.Item(0)), "b.txt", false) {} }

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveChangedSinceViewed("a.zip")), result)
        assertArrayEquals(before, zip.readBytes())
    }

    @Test
    fun `고칠 수 없는 이름의 압축 파일은 열지 않고 실패한다`() {
        val result = runBlocking { edit.rename(ArchiveEntryTarget(File(dir, "a.rar").path, ArchiveListingId("x"), emptyList(), ArchiveEntryKey.Item(0)), "b", false) {} }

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

        val result = runBlocking { edit.delete(ArchiveEntrySelection(zip.path, ArchiveListingId("old"), emptyList(), setOf(ArchiveEntryKey.Item(0)))) {} }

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
        assertEquals(listOf(WriteConflict("a.txt", "a.zip/dir", WriteConflictKind.FILE)), asked)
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

    private fun move(
        zip: File,
        folderNames: List<String>,
        keys: Set<ArchiveEntryKey>,
        destination: List<String>,
        resolveConflict: WriteConflictResolver = WriteConflictResolver { throw AssertionError("묻지 않아야 함: $it") },
    ): IoResult<Unit> = runBlocking { edit.move(ArchiveEntrySelection(zip.path, listingOf(zip), folderNames, keys), destination, resolveConflict) {} }

    private fun delete(zip: File, folderNames: List<String>, keys: Set<ArchiveEntryKey>): IoResult<Unit> =
        runBlocking { edit.delete(ArchiveEntrySelection(zip.path, listingOf(zip), folderNames, keys)) {} }

    private fun listingOf(zip: File): ArchiveListingId =
        ZipFile(zip).apply { charset = Charsets.UTF_8 }.use { zf -> listingIdOf(zipHeadersOf(zf).map(::zipEntryInfoOf)) }

    private fun rename(zip: File, folderNames: List<String>, key: ArchiveEntryKey, newName: String, overwrite: Boolean = false): IoResult<Unit> {
        return runBlocking { edit.rename(ArchiveEntryTarget(zip.path, listingOf(zip), folderNames, key), newName, overwrite) {} }
    }

    private fun zipOf(vararg entries: Pair<String, String>): File =
        File(dir, "a.zip").also { file ->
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
        const val PASSWORD = "pw"
    }
}
