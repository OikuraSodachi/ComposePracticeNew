package com.todokanai.composepracticenew.datasource

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ZipPasswordDeviceTest {

    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "zip-password-test").apply { mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun zip4j_2_11_6이_한글_비밀번호로_만든_AES_ZIP을_푼다() {
        val zip = Zip4j2116AesZip.writeTo(File(dir, "in.zip"))

        assertEquals(IoResult.Done, extract(zip, Zip4j2116AesZip.PASSWORD))

        assertEquals(Zip4j2116AesZip.CONTENT, File(dir, "restored/${Zip4j2116AesZip.ENTRY_NAME}").readText())
    }

    @Test
    fun 한글_비밀번호로_압축한_ZIP을_같은_비밀번호로_푼다() {
        val source = File(dir, "new.txt").apply { writeText("new content") }
        val compressed = runBlocking {
            LocalArchiveCompression(mapOf(ArchiveFormat.ZIP to ZipArchiveCompressor()), UnexpectedLeftoverDiscarder, Dispatchers.IO)
                .compress(setOf(source.path), dir.path, "out", ArchiveFormat.ZIP, ArchivePassword(Zip4j2116AesZip.PASSWORD)) {}
        }
        assertEquals(IoResult.Done, compressed)

        assertEquals(IoResult.Done, extract(File(dir, "out.zip"), Zip4j2116AesZip.PASSWORD))

        assertEquals("new content", File(dir, "restored/new.txt").readText())
    }

    private fun extract(zip: File, password: String): IoResult<Unit> = runBlocking {
        LocalArchiveExtraction(setOf(ZipArchiveExtractor()), UnexpectedLeftoverDiscarder, Dispatchers.IO)
            .unzip(zip.path, File(dir, "restored").apply { mkdirs() }.path, ExtractLayout.IntoDestination, { error("겹침 없음: $it") }, { _, _ -> ArchivePassword(password) }) {}
    }
}
