package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.repository.UploadEntryNamesRepositoryImpl
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * 로컬 작업이 심볼릭 링크를 따라가지 않는지 검증하는 단위 테스트(#320).
 * 삭제는 링크 자신만 지우고, 항목을 하나씩 다루는 작업(복사·이동·이름 변경의 합치기·압축·업로드 전 이름 읽기)은 링크를 건너뛰어 실패로 알린다.
 * 복사·이동·압축 해제는 목적지 자리의 같은 이름 링크도 따라가지 않고 건너뛰어 실패로 알린다(#338).
 * 링크를 만들 수 없는 환경에서는 건너뛴다.
 */
class LocalTreeSymlinkTest {

    /** 테스트 트리를 둘 로컬 임시 디렉터리. */
    private val dir: File = Files.createTempDirectory("local-tree-symlink-test").toFile()
    /** 링크가 가리킬, 작업 대상 밖의 폴더. */
    private val outside = File(dir, "outside").apply { mkdirs(); File(this, "keep.txt").writeText("K") }
    private val source = File(dir, "src").apply { mkdirs(); File(this, "a.txt").writeText("A") }
    /** 복사·이동 목적지 폴더. */
    private val target = File(dir, "dst").apply { mkdirs() }

    @After
    fun tearDown() {
        // 링크를 따라가지 않고 지운다 — 순환 링크가 있어도 끝나고, 링크 대상을 두 번 지우지 않도록
        dir.localTreeBottomUp().forEach { it.file.delete() }
    }

    @Test
    fun `순회는 링크를 항목으로 내놓되 안으로 들어가지 않는다`() {
        assumeSymlink(File(source, "loop"), source)

        val entries = source.localTreeTopDown().associate { source.slashRelativePathOf(it.file) to it.kind }

        assertEquals(mapOf("" to LocalTreeEntryKind.DIRECTORY, "a.txt" to LocalTreeEntryKind.FILE, "loop" to LocalTreeEntryKind.LINK), entries)
    }

    @Test
    fun `삭제는 트리 안의 링크 자신만 지우고 링크가 가리키는 폴더는 남긴다`() = runBlocking {
        assumeSymlink(File(source, "link"), outside)

        assertEquals(IoResult.Done, LocalEntryMutator().delete(setOf(source.path)) {})

        assertFalse(source.exists())
        assertEquals("K", File(outside, "keep.txt").readText())
    }

    @Test
    fun `삭제 대상 자신이 링크면 링크만 지운다`() = runBlocking {
        val link = File(dir, "link")
        assumeSymlink(link, outside)

        assertEquals(IoResult.Done, LocalEntryMutator().delete(setOf(link.path)) {})

        assertFalse(Files.exists(link.toPath(), LinkOption.NOFOLLOW_LINKS))
        assertEquals("K", File(outside, "keep.txt").readText())
    }

    @Test
    fun `복사는 순환 링크를 따라가지 않고 끝나며 링크를 건너뛴 실패로 알린다`() = runBlocking {
        assumeSymlink(File(source, "loop"), source)

        val result = transfer(samePartition = false).copy(setOf(source.path), target.path, UnexpectedConflictResolver) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("src/loop", FailureReason.UnsupportedLink()))), result)
        assertEquals(listOf("a.txt"), File(target, "src").list()!!.toList())
    }

    @Test
    fun `여러 항목 복사에서 뒤 항목이 입출력 실패로 멈춰도 앞 항목에서 건너뛴 링크를 함께 알린다(#502)`() = runBlocking {
        assumeSymlink(File(source, "link"), outside)
        // 대상의 같은 이름 파일이 bad 폴더의 겹침을 묻게 하고, 묻는 쪽이 입출력 실패를 던져 링크를 모은 뒤에 실패를 만든다
        val bad = File(dir, "bad").apply { mkdirs() }
        File(target, "bad").writeText("file")
        val failingResolver = WriteConflictResolver { throw IOException("만들 수 없음") }

        val result = transfer(samePartition = false).copy(linkedSetOf(source.path, bad.path), target.path, failingResolver) {}

        val failures = (result as IoResult.PartiallyFailed).failures
        assertEquals(listOf("src/link", "bad"), failures.map { it.path })
        assertEquals(FailureReason.UnsupportedLink(), failures.first().reason)
    }

    @Test
    fun `다른 파티션으로 이동하면 링크는 원래 자리에 남고 나머지만 옮긴다`() = runBlocking {
        assumeSymlink(File(source, "link"), outside)

        val result = transfer(samePartition = false).move(setOf(source.path), target.path, UnexpectedConflictResolver) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("src/link", FailureReason.UnsupportedLink()))), result)
        assertEquals("A", File(target, "src/a.txt").readText())
        assertTrue(Files.isSymbolicLink(File(source, "link").toPath()))
        assertEquals("K", File(outside, "keep.txt").readText())
    }

    @Test
    fun `같은 파티션에서 합치며 이동할 때 링크가 가리키는 폴더 안을 꺼내 옮기지 않는다`() = runBlocking {
        File(target, "src").mkdirs()
        assumeSymlink(File(source, "link"), outside)
        // 같은 이름의 폴더가 있으면 합치기로 내려가 안쪽 항목을 하나씩 다룬다
        val result = transfer(samePartition = true).move(setOf(source.path), target.path, ProceedingConflictResolver) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("src/link", FailureReason.UnsupportedLink()))), result)
        assertEquals("A", File(target, "src/a.txt").readText())
        assertEquals("K", File(outside, "keep.txt").readText())
    }

    @Test
    fun `선택한 항목 자신이 링크면 이동하지 않고 실패로 알린다`() = runBlocking {
        val link = File(dir, "link")
        assumeSymlink(link, outside)

        val result = transfer(samePartition = true).move(setOf(link.path), target.path, UnexpectedConflictResolver) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("link", FailureReason.UnsupportedLink()))), result)
        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertFalse(File(target, "link").exists())
    }

    @Test
    fun `이름 변경의 합치기는 링크가 있으면 아무것도 옮기지 않고 실패한다`() = runBlocking {
        val dest = File(dir, "dest").apply { mkdirs() }
        assumeSymlink(File(source, "link"), outside)

        val result = LocalEntryMutator().rename(source.path, dest.name, overwrite = true)

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("dest/link")), result)
        assertEquals("A", File(source, "a.txt").readText())
        assertEquals("K", File(outside, "keep.txt").readText())
    }

    @Test
    fun `링크의 이름을 그 링크가 가리키는 파일 이름으로 바꾸면 파일을 링크로 대신하지 않고 실패한다`() = runBlocking {
        val file = File(dir, "a.txt").apply { writeText("A") }
        val link = File(dir, "b")
        assumeSymlink(link, file.absoluteFile)

        val result = LocalEntryMutator().rename(link.path, file.name, overwrite = false)

        assertTrue("$result", result is IoResult.ItemFailed)
        assertFalse(Files.isSymbolicLink(file.toPath()))
        assertEquals("A", file.readText())
    }

    @Test
    fun `링크를 같은 이름의 파일 위에 덮어쓰는 이름 변경은 파일을 바꾸지 않고 실패한다`() = runBlocking {
        val file = File(dir, "c.txt").apply { writeText("C") }
        val link = File(dir, "link")
        assumeSymlink(link, File(outside, "keep.txt").absoluteFile)

        val result = LocalEntryMutator().rename(link.path, file.name, overwrite = true)

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("c.txt")), result)
        assertEquals("C", file.readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
    }

    @Test
    fun `파일을 같은 이름의 링크 위에 덮어쓰는 이름 변경은 링크와 그 대상을 바꾸지 않고 실패한다`() = runBlocking {
        val file = File(dir, "c.txt").apply { writeText("C") }
        val link = File(dir, "link")
        assumeSymlink(link, File(outside, "keep.txt").absoluteFile)

        val result = LocalEntryMutator().rename(file.path, link.name, overwrite = true)

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("link")), result)
        assertEquals("C", file.readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertEquals("K", File(outside, "keep.txt").readText())
    }

    @Test
    fun `지우지 못한 끊긴 링크는 없는 항목으로 보지 않고 실패로 알린다`() = runBlocking {
        val link = File(dir, "dangling")
        assumeSymlink(link, File(dir, "missing"))

        val result = LocalEntryMutator { false }.delete(setOf(link.path)) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("dangling", null))), result)
    }

    @Test
    fun `압축은 링크를 넣지 않고 나머지로 만든 뒤 넣지 못한 링크를 알린다`() = runBlocking {
        assumeSymlink(File(source, "loop"), source)
        val compression = LocalArchiveCompression(mapOf(ArchiveFormat.ZIP to ZipArchiveCompressor()), UnexpectedLeftoverDiscarder)

        val result = compression.compress(setOf(source.path), dir.path, "out", ArchiveFormat.ZIP, password = null) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("src/loop", FailureReason.UnsupportedLink()))), result)
        ZipFile(File(dir, "out.zip")).use { zip -> assertEquals(listOf("src/", "src/a.txt"), zip.entries().toList().map { it.name }) }
    }

    @Test
    fun `업로드 전 이름 읽기는 업로드가 올리지 않는 링크를 넣지 않는다`() = runBlocking {
        assumeSymlink(File(source, "loop"), source)

        val result = UploadEntryNamesRepositoryImpl().folderEntryNames(listOf(source.path))

        assertEquals(mapOf("src" to listOf("a.txt")), result.associate { it.folderLabel to it.names })
    }

    @Test
    fun `복사 목적지의 같은 이름 폴더가 원본을 가리키는 링크면 따라가 합치지 않고 원본을 비우지 않는다`() = runBlocking {
        val link = File(target, "src")
        assumeSymlink(link, source.absoluteFile)

        val result = transfer(samePartition = false).copy(setOf(source.path), target.path, ProceedingConflictResolver) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("src", FailureReason.UnsupportedLink()))), result)
        assertEquals("A", File(source, "a.txt").readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
    }

    @Test
    fun `복사 목적지의 같은 이름 파일이 링크면 덮어쓰지 않고 링크가 가리키는 파일을 비우지 않는다`() = runBlocking {
        val link = File(target, "a.txt")
        assumeSymlink(link, File(outside, "keep.txt").absoluteFile)

        val result = transfer(samePartition = false).copy(setOf(File(source, "a.txt").path), target.path, ProceedingConflictResolver) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("a.txt", FailureReason.UnsupportedLink()))), result)
        assertEquals("K", File(outside, "keep.txt").readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
    }

    @Test
    fun `같은 파티션에서 합치며 이동할 때 목적지 안의 링크 자리는 건너뛰고 원본을 남긴다`() = runBlocking {
        val merged = File(target, "src").apply { mkdirs() }
        assumeSymlink(File(merged, "a.txt"), File(outside, "keep.txt").absoluteFile)

        val result = transfer(samePartition = true).move(setOf(source.path), target.path, ProceedingConflictResolver) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("src/a.txt", FailureReason.UnsupportedLink()))), result)
        assertEquals("A", File(source, "a.txt").readText())
        assertTrue(Files.isSymbolicLink(File(merged, "a.txt").toPath()))
        assertEquals("K", File(outside, "keep.txt").readText())
    }

    @Test
    fun `압축 해제는 목적지의 같은 이름 폴더 링크 안에 풀지 않고 실패로 알린다`() = runBlocking {
        val archive = File(dir, "in.zip")
        ZipOutputStream(archive.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("d/new.txt"))
            zos.write("N".toByteArray())
            zos.closeEntry()
        }
        assumeSymlink(File(target, "d"), outside.absoluteFile)

        val result = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), UnexpectedLeftoverDiscarder).unzip(setOf(archive.path), target.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) {}

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("d", FailureReason.UnsupportedLink()))), result)
        assertFalse(File(outside, "new.txt").exists())
    }

    @Test
    fun `압축 해제는 링크 자리와 루트 밖 항목을 함께 만나면 둘 다 항목 이름으로 알린다`() = runBlocking {
        val archive = File(dir, "in.zip")
        ZipOutputStream(archive.outputStream()).use { zos ->
            listOf("d/new.txt", "../evil.txt").forEach { name ->
                zos.putNextEntry(ZipEntry(name))
                zos.write("N".toByteArray())
                zos.closeEntry()
            }
        }
        assumeSymlink(File(target, "d"), outside.absoluteFile)

        val result = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), UnexpectedLeftoverDiscarder).unzip(setOf(archive.path), target.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) {}

        val expected = listOf(FailedItem("d", FailureReason.UnsupportedLink()), FailedItem("../evil.txt", FailureReason.UnsafeArchiveEntryPath))
        assertEquals(IoResult.PartiallyFailed(expected), result)
        assertFalse(File(outside, "new.txt").exists())
    }

    @Test
    fun `바로 풀기는 링크로 들어온 목적지 폴더 자신에는 그대로 푼다`() = runBlocking {
        val archive = File(dir, "in.zip")
        ZipOutputStream(archive.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("new.txt"))
            zos.write("N".toByteArray())
            zos.closeEntry()
        }
        val linkedDest = File(dir, "linkedDest")
        assumeSymlink(linkedDest, target.absoluteFile)

        val result = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), UnexpectedLeftoverDiscarder).unzip(setOf(archive.path), linkedDest.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) {}

        assertEquals(IoResult.Done, result)
        assertEquals("N", File(target, "new.txt").readText())
    }

    @Test
    fun `아카이브 폴더 자리가 링크면 그 아카이브를 풀지 않고 실패로 알리며 진행률은 끝까지 간다`() = runBlocking {
        val archive = zipOf("in.zip", "new.txt")
        val link = File(target, "in")
        assumeSymlink(link, outside.absoluteFile)
        val states = mutableListOf<ProgressPhase>()

        val result = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), UnexpectedLeftoverDiscarder).unzip(setOf(archive.path), target.path, ExtractLayout.IntoArchiveFolder, UnexpectedConflictResolver, UnexpectedPasswordProvider) { states += it }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("in", FailureReason.UnsupportedLink()))), result)
        assertFalse(File(outside, "new.txt").exists())
        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertCompleted(states)
    }

    @Test
    fun `아카이브 폴더 안의 링크 자리는 아카이브 폴더 이름을 붙여 실패로 알린다`() = runBlocking {
        val archive = zipOf("in.zip", "d/new.txt")
        val link = File(target, "in/d")
        link.parentFile!!.mkdirs()
        assumeSymlink(link, outside.absoluteFile)
        val states = mutableListOf<ProgressPhase>()

        val result = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), UnexpectedLeftoverDiscarder).unzip(setOf(archive.path), target.path, ExtractLayout.IntoArchiveFolder, UnexpectedConflictResolver, UnexpectedPasswordProvider) { states += it }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("in/d", FailureReason.UnsupportedLink()))), result)
        assertFalse(File(outside, "new.txt").exists())
        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertCompleted(states)
    }

    @Test
    fun `압축 해제의 파일 항목 자리가 파일 링크면 덮어쓰지 않고 링크가 가리키는 파일을 비우지 않는다`() = runBlocking {
        val archive = zipOf("in.zip", "a.txt")
        val link = File(target, "a.txt")
        assumeSymlink(link, File(outside, "keep.txt").absoluteFile)
        val states = mutableListOf<ProgressPhase>()

        val result = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), UnexpectedLeftoverDiscarder).unzip(setOf(archive.path), target.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) { states += it }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("a.txt", FailureReason.UnsupportedLink()))), result)
        assertEquals("K", File(outside, "keep.txt").readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertCompleted(states)
    }

    @Test
    fun `같은 파티션 이동에서 최상위 폴더 자리가 링크면 옮기지 않고 원본을 남기며 실패로 알린다`() = runBlocking {
        val link = File(target, "src")
        assumeSymlink(link, outside.absoluteFile)
        val states = mutableListOf<ProgressPhase>()

        val result = transfer(samePartition = true).move(setOf(source.path), target.path, ProceedingConflictResolver) { states += it }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("src", FailureReason.UnsupportedLink()))), result)
        assertEquals("A", File(source, "a.txt").readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
        assertEquals(listOf("keep.txt"), outside.list()!!.toList())
        assertCompleted(states)
    }

    @Test
    fun `링크로 들어온 목적지 폴더에는 그대로 복사한다`() = runBlocking {
        val linkedDest = File(dir, "linkedDest")
        assumeSymlink(linkedDest, target.absoluteFile)

        val result = transfer(samePartition = false).copy(setOf(File(source, "a.txt").path), linkedDest.path, UnexpectedConflictResolver) {}

        assertEquals(IoResult.Done, result)
        assertEquals("A", File(target, "a.txt").readText())
    }

    @Test
    fun `같은 파티션에서 겹치지 않는 폴더를 옮기면 안쪽 링크도 링크 그대로 함께 옮긴다`() = runBlocking {
        assumeSymlink(File(source, "link"), outside)

        val result = transfer(samePartition = true).move(setOf(source.path), target.path, UnexpectedConflictResolver) {}

        assertEquals(IoResult.Done, result)
        assertTrue(Files.isSymbolicLink(File(target, "src/link").toPath()))
        assertEquals("K", File(outside, "keep.txt").readText())
    }

    @Test
    fun `업로드 전 이름 읽기는 경로 자신이 폴더 링크면 읽지 않는다`() = runBlocking {
        val link = File(dir, "lnk")
        assumeSymlink(link, source)

        assertEquals(emptyList<Any>(), UploadEntryNamesRepositoryImpl().folderEntryNames(listOf(link.path)))
    }

    /** 마지막 진행 상태가 모든 파일을 처리한 100%인지 확인한다. */
    private fun assertCompleted(states: List<ProgressPhase>) {
        val last = states.last().asBytes()
        assertEquals(100, last.asKnown().percent)
        assertEquals(last.fileCount, last.fileIndex)
    }

    /**
     * [entryNames]를 담은 [name] ZIP 파일을 목적지 밖에 만든다. 항목 내용은 "N"이다.
     * @param entryNames 담을 '/' 구분 항목 경로
     */
    private fun zipOf(name: String, vararg entryNames: String): File =
        File(dir, name).also { file ->
            ZipOutputStream(file.outputStream()).use { zos ->
                entryNames.forEach { entryName ->
                    zos.putNextEntry(ZipEntry(entryName))
                    zos.write("N".toByteArray())
                    zos.closeEntry()
                }
            }
        }

    /** 같은 이름의 항목을 만나면 언제나 진행(폴더는 합치기)을 고르는 충돌 판정자. */
    private val ProceedingConflictResolver = WriteConflictResolver { ConflictChoice.PROCEED }

    /**
     * 파티션 판별을 정하고 여유 공간은 넉넉한 transfer를 만든다.
     * @param samePartition 원본과 목적지를 같은 파티션으로 볼지 여부
     */
    private fun transfer(samePartition: Boolean) = LocalTreeTransfer(isSamePartition = { _, _ -> samePartition }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder)
}
