package com.todokanai.composepracticenew.datasource

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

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
        val append = ZipArchiveAppend(ZipArchiveRewrite({ Long.MAX_VALUE }, {}, UnexpectedLeftoverDiscarder, Dispatchers.IO), Dispatchers.IO)

        val result = runBlocking {
            append.addFiles(setOf(fileOf("a\\b.txt", "backslash").path), File(dir, "out.zip").path, ArchiveFolderPath.ROOT, { error("겹침 없음: $it") }, { _, _ -> error("비밀번호 없음") }) {}
        }

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("a/" to "", "a/b.txt" to "nested", "a\\b.txt" to "backslash"), contentsOf(File(dir, "out.zip")))
    }

    @Test
    fun 역슬래시로_끝나는_ZIP_항목은_내용이_있으면_파일로_빈_폴더면_폴더로_푼다() {
        val zip = File(dir, "in.zip")
        ZipOutputStream(zip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("x\\"))
            zos.write("content".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("empty\\").apply { method = ZipEntry.STORED; size = 0; crc = 0 })
            zos.closeEntry()
        }

        val result = extract(zip) { _, _ -> error("비밀번호 없음") }

        assertEquals(IoResult.Done, result)
        assertEquals("content", File(dir, "restored/x\\").readText())
        assertTrue(File(dir, "restored/empty\\").isDirectory)
    }

    @Test
    fun 역슬래시로_끝나는_암호화된_ZIP_항목은_비밀번호를_물어_파일로_푼다() {
        val zip = File(dir, "in.zip")
        ZipFile(zip, "pw".toCharArray()).use { it.addFile(fileOf("nameQ", "secret"), aes()) }
        zip.writeBytes(String(zip.readBytes(), Charsets.ISO_8859_1).replace("nameQ", "name\\").toByteArray(Charsets.ISO_8859_1))

        val result = extract(zip) { _, _ -> ArchivePassword("pw") }

        assertEquals(IoResult.Done, result)
        assertEquals("secret", File(dir, "restored/name\\").readText())
    }

    private fun extract(zip: File, passwords: ArchivePasswordProvider): IoResult<Unit> = runBlocking {
        LocalArchiveExtraction(setOf(ZipArchiveExtractor()), UnexpectedLeftoverDiscarder, Dispatchers.IO)
            .unzip(zip.path, File(dir, "restored").apply { mkdirs() }.path, ExtractLayout.IntoDestination, { error("겹침 없음: $it") }, passwords) {}
    }

    private fun aes() = ZipParameters().apply {
        isEncryptFiles = true
        encryptionMethod = EncryptionMethod.AES
        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
    }

    private fun compress(source: File): IoResult<Unit> = runBlocking {
        LocalArchiveCompression(mapOf(ArchiveFormat.ZIP to ZipArchiveCompressor()), UnexpectedLeftoverDiscarder, Dispatchers.IO)
            .compress(setOf(source.path), dir.path, "out", ArchiveFormat.ZIP, password = null) {}
    }

    private fun fileOf(path: String, text: String): File = File(dir, path).apply { parentFile!!.mkdirs(); writeText(text) }

    private fun contentsOf(zip: File): Map<String, String> = ZipFile(zip).use { zf ->
        zf.fileHeaders.associate { header -> header.fileName to if (header.isDirectory) "" else zf.getInputStream(header).use { String(it.readBytes()) } }
    }
}
