package com.todokanai.composepracticenew.datasource

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackslashNameDeviceTest {

    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "backslash-name-test").apply { mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun 상대_경로는_이름의_역슬래시를_구분자로_바꾸지_않는다() {
        val file = fileOf("src/sub/x\\y.txt", "")

        assertEquals("sub/x\\y.txt", File(dir, "src").slashRelativePathOf(file))
    }

    @Test
    fun 압축은_역슬래시가_든_이름과_폴더_안의_파일을_따로_담는다() {
        fileOf("src/x\\y.txt", "backslash")
        fileOf("src/x/y.txt", "nested")

        val result = compress(File(dir, "src"))

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("src/" to "", "src/x\\y.txt" to "backslash", "src/x/" to "", "src/x/y.txt" to "nested"), contentsOf(File(dir, "out.zip")))
    }

    @Test
    fun 역슬래시로_끝나는_파일은_담지_않고_원래_이름으로_알린다() {
        fileOf("src/x\\", "lost")
        fileOf("src/keep.txt", "keep")

        val result = compress(File(dir, "src"))

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("src/x\\", FailureReason.FileNameEndsWithBackslash))), result)
        assertEquals(mapOf("src/" to "", "src/keep.txt" to "keep"), contentsOf(File(dir, "out.zip")))
    }

    @Test
    fun 추가는_역슬래시만_다른_기존_항목을_같은_자리로_보지_않는다() {
        fileOf("a/b.txt", "nested")
        compress(File(dir, "a"))
        val append = ZipArchiveAppend(ZipArchiveRewrite({ Long.MAX_VALUE }, {}, UnexpectedLeftoverDiscarder))

        val result = runBlocking {
            append.addFiles(setOf(fileOf("a\\b.txt", "backslash").path), File(dir, "out.zip").path, emptyList(), { error("겹침 없음: $it") }, { _, _ -> error("비밀번호 없음") }) {}
        }

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("a/" to "", "a/b.txt" to "nested", "a\\b.txt" to "backslash"), contentsOf(File(dir, "out.zip")))
    }

    private fun compress(source: File): IoResult<Unit> = runBlocking {
        LocalArchiveCompression(mapOf(ArchiveFormat.ZIP to ZipArchiveCompressor()), UnexpectedLeftoverDiscarder)
            .compress(setOf(source.path), dir.path, "out", ArchiveFormat.ZIP, password = null) {}
    }

    private fun fileOf(path: String, text: String): File = File(dir, path).apply { parentFile!!.mkdirs(); writeText(text) }

    private fun contentsOf(zip: File): Map<String, String> = ZipFile(zip).use { zf ->
        zf.fileHeaders.associate { header -> header.fileName to if (header.isDirectory) "" else zf.getInputStream(header).use { String(it.readBytes()) } }
    }
}
