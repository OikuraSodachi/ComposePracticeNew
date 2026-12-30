package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import kotlin.random.Random

class ZipArchiveCompressorTest {

    private val dir: File = Files.createTempDirectory("zip-compressor-test").toFile()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `항목을 쓰다 출력이 실패하면 첫 실패를 던지고 출력을 닫는다`() {
        val output = FailingOutput(capacity = 1_000)

        val thrown = assertThrows(IOException::class.java) { writeRandomFile(output) }

        assertSame(output.failures.first(), thrown)
        assertTrue(output.closed)
    }

    @Test
    fun `목차를 쓰다 출력이 실패해도 출력을 닫는다`() {
        val complete = FailingOutput(capacity = Int.MAX_VALUE).also(::writeRandomFile)
        val output = FailingOutput(capacity = complete.written - 1)

        assertThrows(IOException::class.java) { writeRandomFile(output) }

        assertTrue(output.closed)
    }

    @Test
    fun `만든 압축 파일을 앱이 다시 열 수 없으면 실패한다`() {
        val output = File(dir, "out.zip")
        val unreopenable = listOf(ArchiveSource.Folder("n".repeat(ZIP_ENTRY_PATH_LIMIT_BYTES)))

        val thrown = assertThrows(LocalFailureException::class.java) {
            ZipArchiveCompressor().write(unreopenable, output, password = null, ByteProgressTracker(0, 0, onProgress = {}))
        }

        assertEquals(FailureReason.CreatedArchiveNotReopenable("out.zip"), thrown.reason)
    }

    private fun writeRandomFile(output: OutputStream) {
        val file = File(dir, "a.bin").apply { writeBytes(Random(1).nextBytes(FILE_BYTES)) }
        writeZip(listOf(ArchiveSource.Regular("a.bin", file, file.length())), output, password = null, ByteProgressTracker(file.length(), 1, onProgress = {}))
    }

    private class FailingOutput(private val capacity: Int) : OutputStream() {

        var written = 0
            private set
        var closed = false
            private set
        val failures = mutableListOf<IOException>()

        override fun write(b: Int) = take(1)

        override fun write(b: ByteArray, off: Int, len: Int) = take(len)

        override fun close() {
            closed = true
        }

        private fun take(count: Int) {
            if (count > capacity - written) throw IOException("저장 공간 부족").also { failures += it }
            written += count
        }
    }

    private companion object {
        const val FILE_BYTES = 200_000
    }
}
