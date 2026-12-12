package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 항목 이름을 해석하지 못하는 ZIP을 [ZipArchiveExtractor]가 IOException으로 알려, 충돌 검사와 압축 해제가 앱을 끝내지 않고 실패 결과로 끝나는지 검증하는 단위 테스트(#315 리뷰).
 */
class ZipUndecodableEntryTest {

    /** 아카이브와 목적지를 둘 임시 디렉터리. */
    private val dir: File = Files.createTempDirectory("zip-undecodable-test").toFile()
    private val dest: File = File(dir, "dest").apply { mkdirs() }
    /** 검증 대상. ZIP 추출기만 둔다. */
    private val extraction = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), UnexpectedLeftoverDiscarder)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `UTF-8이 아닌 이름의 ZIP은 풀지 않고 실패 결과로 돌려준다`() {
        val result = runBlocking { extraction.unzip(setOf(cp949Zip().path), dest.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) {} }

        assertTrue(result !is IoResult.Success)
        assertTrue(dest.list()!!.isEmpty())
    }

    @Test
    fun `이름에 U+FFFD가 든 항목도 해석하지 못한 이름으로 실패한다`() {
        val zip = File(dir, "a.zip").also { file ->
            ZipOutputStream(file.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("a\uFFFD.txt"))
                zos.write("x".toByteArray())
                zos.closeEntry()
            }
        }

        val thrown = assertThrows(LocalFailureException::class.java) { ZipArchiveExtractor().entries(zip.path, unexpectedPasswordSession()) }

        assertEquals(FailureReason.ArchiveEntryNameUnreadable, thrown.reason)
    }

    @Test
    fun `고른 항목 밖에 UTF-8이 아닌 이름이 있어도 풀지 않고 실패한다`() {
        val zip = File(dir, "a.zip").also { file ->
            ZipOutputStream(file.outputStream(), Charset.forName("MS949")).use { zos ->
                listOf("a.txt", "한글.txt").forEach { name ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write("x".toByteArray())
                    zos.closeEntry()
                }
            }
        }
        val tracker = ByteProgressTracker(1, 1, onProgress = {})
        val writer = ArchiveEntryWriter(ExtractionRoot(dest), UnexpectedConflictAsk, tracker, UnexpectedLeftoverDiscarder)

        val thrown = assertThrows(LocalFailureException::class.java) {
            ZipArchiveExtractor().extract(zip.path, writer, unexpectedPasswordSession(), tracker, ExtractionScope.Selected(mapOf(0 to "a.txt")))
        }

        assertEquals(FailureReason.ArchiveEntryNameUnreadable, thrown.reason)
        assertTrue(dest.list()!!.isEmpty())
    }

    /** UTF-8 표시 없이 CP949로 이름을 적은(Windows 탐색기로 만든 한글 이름 ZIP과 같은) ZIP 파일을 만든다. */
    private fun cp949Zip(): File =
        File(dir, "a.zip").also { file ->
            ZipOutputStream(file.outputStream(), Charset.forName("MS949")).use { zos ->
                zos.putNextEntry(ZipEntry("한글.txt"))
                zos.write("x".toByteArray())
                zos.closeEntry()
            }
        }
}
