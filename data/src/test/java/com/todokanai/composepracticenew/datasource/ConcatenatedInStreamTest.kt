package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import net.sf.sevenzipjbinding.ISeekableStream
import net.sf.sevenzipjbinding.SevenZipException
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class ConcatenatedInStreamTest {

    private val dir: File = Files.createTempDirectory("concatenated-stream-test").toFile()

    private val failures = StreamFailureLog()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `볼륨 경계를 넘어 끝까지 읽으면 이어 붙인 내용이 된다`() {
        ConcatenatedInStream(files("abc", "", "de", "fghij"), failures).use { stream ->
            assertArrayEquals("abcdefghij".toByteArray(), readAll(stream))
        }
    }

    @Test
    fun `한 번의 읽기는 볼륨 경계를 넘지 않는다`() {
        ConcatenatedInStream(files("abc", "de"), failures).use { stream ->
            val buffer = ByteArray(10)
            assertEquals(3, stream.read(buffer))
            assertEquals(2, stream.read(buffer))
            assertEquals(0, stream.read(buffer))
        }
    }

    @Test
    fun `기준마다 옮긴 위치에서 읽는다`() {
        ConcatenatedInStream(files("abc", "de", "fgh"), failures).use { stream ->
            assertEquals(4L, stream.seek(4, ISeekableStream.SEEK_SET))
            assertEquals("e", readString(stream, 1))
            assertEquals(6L, stream.seek(1, ISeekableStream.SEEK_CUR))
            assertEquals("gh", readString(stream, 5))
            assertEquals(6L, stream.seek(-2, ISeekableStream.SEEK_END))
            assertEquals("gh", readString(stream, 5))
        }
    }

    @Test
    fun `연 뒤에 줄어든 볼륨은 그 볼륨이 바뀐 실패로 남기고 라이브러리에는 SevenZipException으로 알린다`() {
        val volumes = files("abc", "de")
        ConcatenatedInStream(volumes, failures).use { stream ->
            volumes[1].writeText("")
            stream.seek(3, ISeekableStream.SEEK_SET)

            assertThrows(SevenZipException::class.java) { stream.read(ByteArray(2)) }

            assertEquals(FailureReason.ArchiveChangedWhileReading("a.7z.002"), (failures.first as LocalFailureException).reason)
        }
    }

    @Test
    fun `알 수 없는 기준의 이동은 구현 오류로 남긴다`() {
        ConcatenatedInStream(files("abc"), failures).use { stream ->
            assertThrows(SevenZipException::class.java) { stream.seek(0, UNKNOWN_SEEK_ORIGIN) }

            assertTrue(failures.first is IllegalArgumentException)
        }
    }

    @Test
    fun `비우면 이전 실패를 남기지 않는다`() {
        ConcatenatedInStream(files("abc"), failures).use { stream ->
            assertThrows(SevenZipException::class.java) { stream.seek(0, UNKNOWN_SEEK_ORIGIN) }
            failures.clear()

            assertEquals(null, failures.first)
        }
    }

    private fun files(vararg contents: String): List<File> =
        contents.mapIndexed { i, content -> File(dir, "a.7z.%03d".format(i + 1)).apply { writeText(content) } }

    private fun readAll(stream: ConcatenatedInStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(2)
        while (true) {
            val read = stream.read(buffer)
            if (read == 0) return out.toByteArray()
            out.write(buffer, 0, read)
        }
    }

    private fun readString(stream: ConcatenatedInStream, size: Int): String {
        val buffer = ByteArray(size)
        return String(buffer, 0, stream.read(buffer))
    }

    private companion object {
        const val UNKNOWN_SEEK_ORIGIN = 99
    }
}
