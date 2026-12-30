package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import net.sf.sevenzipjbinding.ISeekableStream
import net.sf.sevenzipjbinding.SevenZipException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView

class SevenZipInputTest {

    private val dir: File = Files.createTempDirectory("seven-zip-input-test").toFile()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `요청한 볼륨이 있으면 지금 볼륨이 되고 없으면 빠진 볼륨으로 남는다`() {
        val first = volumes("a.part1.rar", "a.part2.rar")

        SevenZipInput.SelfLocating(first).use { input ->
            input.stream()
            input.open("a.part2.rar")
            assertNull(input.open("a.part3.rar"))

            assertEquals(File(dir, "a.part2.rar").path to "a.part3.rar", input.currentVolumeName to input.missingVolume)
        }
    }

    @Test
    fun `다시 열면 지금 볼륨은 시작 파일이 되고 빠진 볼륨 기록은 지워진다`() {
        val first = volumes("a.part1.rar", "a.part2.rar")

        SevenZipInput.SelfLocating(first).use { input ->
            input.stream()
            input.open("a.part2.rar")
            input.open("a.part3.rar")

            input.stream()

            assertEquals(first.path to null, input.currentVolumeName to input.missingVolume)
        }
    }

    @Test
    fun `준 볼륨 수는 이번 열기에서 실제로 준 볼륨만 센다`() {
        val first = volumes("a.part1.rar", "a.part2.rar")

        SevenZipInput.SelfLocating(first).use { input ->
            input.stream()
            input.open("a.part2.rar")
            input.open("a.part3.rar")
            assertEquals(2, input.suppliedVolumeCount)

            input.stream()
            assertEquals(1, input.suppliedVolumeCount)
        }
    }

    @Test
    fun `이전 열기가 읽다 만 볼륨도 다시 주면 처음부터 읽는다`() {
        val first = volumes("a.part1.rar", "a.part2.rar")

        SevenZipInput.SelfLocating(first).use { input ->
            input.stream().read(ByteArray(1))
            input.open("a.part2.rar")!!.read(ByteArray(1))

            assertEquals(0L to 0L, input.stream().seek(0, ISeekableStream.SEEK_CUR) to input.open("a.part2.rar")!!.seek(0, ISeekableStream.SEEK_CUR))
        }
    }

    @Test
    fun `요청한 볼륨을 열지 못하면 그 실패를 읽기 실패로 보관한다`() {
        val first = volumes("a.part1.rar", "a.part2.rar")
        val locked = File(dir, "a.part2.rar")
        assumeUnreadable(locked)

        try {
            SevenZipInput.SelfLocating(first).use { input ->
                input.stream()

                assertThrows(SevenZipException::class.java) { input.open("a.part2.rar") }
                assertTrue(input.readFailure is IOException)
            }
        } finally {
            restoreReadable(locked)
        }
    }

    @Test
    fun `하나를 닫지 못해도 나머지를 모두 닫고 첫 실패에 뒤의 실패를 붙여 던진다`() {
        val closed = mutableListOf<Int>()
        val first = IOException("1")
        val third = IOException("3")
        val closeables = listOf(
            Closeable { closed += 1; throw first },
            Closeable { closed += 2 },
            Closeable { closed += 3; throw third },
        )

        val e = assertThrows(IOException::class.java) { closeAll(closeables) }

        assertEquals(listOf(1, 2, 3), closed)
        assertSame(first, e)
        assertEquals(listOf(third), e.suppressed.toList())
    }

    @Test
    fun `닫기 전까지 연 볼륨을 열어 두고 닫으면 모두 닫는다`() {
        val first = volumes("a.part1.rar", "a.part2.rar")
        val input = SevenZipInput.SelfLocating(first)
        val s1 = input.stream()
        val s2 = input.open("a.part2.rar")!!

        input.stream()
        assertEquals(1, s2.read(ByteArray(1)))

        input.close()
        assertThrows(SevenZipException::class.java) { s1.read(ByteArray(1)) }
        s2.seek(0, ISeekableStream.SEEK_SET)
        assertThrows(SevenZipException::class.java) { s2.read(ByteArray(1)) }
    }

    @Test
    fun `번호 볼륨도 닫기 전까지 열어 두고 닫으면 모두 닫는다`() {
        volumes("a.7z.001", "a.7z.002")
        val input = SevenZipInput.Numbered(listOf(File(dir, "a.7z.001"), File(dir, "a.7z.002")))
        val stream = input.stream()

        input.stream()
        assertEquals(1, stream.read(ByteArray(1)))

        input.close()
        assertThrows(SevenZipException::class.java) { stream.read(ByteArray(1)) }
    }

    private fun volumes(vararg names: String): File = names.map { File(dir, it).apply { writeText("x") } }.first()

    private fun assumeUnreadable(file: File) {
        if (!(file.setReadable(false) && !canOpen(file))) aclViewOf(file)?.let { view -> view.acl = listOf(readDenialOf(view)) + view.acl }
        assumeTrue(!canOpen(file))
    }

    private fun restoreReadable(file: File) {
        file.setReadable(true)
        val view = aclViewOf(file) ?: return
        view.acl = view.acl.filterNot { it.type() == AclEntryType.DENY && AclEntryPermission.READ_DATA in it.permissions() }
    }

    private fun canOpen(file: File): Boolean = try {
        RandomAccessFile(file, "r").close()
        true
    } catch (e: IOException) {
        false
    }

    private fun aclViewOf(file: File): AclFileAttributeView? = Files.getFileAttributeView(file.toPath(), AclFileAttributeView::class.java)

    private fun readDenialOf(view: AclFileAttributeView): AclEntry = AclEntry.newBuilder()
        .setType(AclEntryType.DENY)
        .setPrincipal(view.owner)
        .setPermissions(AclEntryPermission.READ_DATA)
        .build()

    @Test
    fun `비밀번호를 확인하다 입력을 읽지 못하면 틀린 비밀번호로 보지 않고 읽기 실패로 알린다`() {
        val first = volumes("a.7z.001")

        SevenZipInput.Numbered(listOf(first)).use { input ->
            val stream = input.stream()
            truncate(first)

            val e = assertThrows(LocalFailureException::class.java) {
                input.checkingPassword {
                    try {
                        stream.read(ByteArray(1))
                        PasswordCheck.ACCEPTED
                    } catch (e: SevenZipException) {
                        PasswordCheck.WRONG_OR_DAMAGED
                    }
                }
            }

            assertEquals(FailureReason.ArchiveChangedWhileReading("a.7z.001"), e.reason)
        }
    }

    @Test
    fun `입력을 읽는 데 문제가 없었으면 비밀번호 확인 결과를 그대로 돌려준다`() {
        SevenZipInput.Numbered(listOf(volumes("a.7z.001"))).use { input ->
            input.stream()

            assertEquals(PasswordCheck.WRONG_OR_DAMAGED, input.checkingPassword { PasswordCheck.WRONG_OR_DAMAGED })
        }
    }

    @Test
    fun `스트림 앞을 가리키는 seek는 라이브러리의 예외로 알리고 읽기 실패로 보관하지 않는다`() {
        SevenZipInput.Numbered(listOf(volumes("a.7z.001"))).use { input ->
            val stream = input.stream()

            assertThrows(SevenZipException::class.java) { stream.seek(-1, ISeekableStream.SEEK_SET) }

            assertNull(input.readFailure)
            assertEquals(0L, stream.seek(0, ISeekableStream.SEEK_CUR))
        }
    }

    @Test
    fun `비밀번호를 확인하다 스트림 앞을 가리키는 seek가 나면 틀렸거나 손상으로 본다`() {
        SevenZipInput.Numbered(listOf(volumes("a.7z.001"))).use { input ->
            val stream = input.stream()

            val result = input.checkingPassword {
                try {
                    stream.seek(-1, ISeekableStream.SEEK_SET)
                    PasswordCheck.ACCEPTED
                } catch (e: SevenZipException) {
                    PasswordCheck.WRONG_OR_DAMAGED
                }
            }

            assertEquals(PasswordCheck.WRONG_OR_DAMAGED, result)
        }
    }

    @Test
    fun `다시 열다 입력을 읽지 못하면 라이브러리의 예외가 아니라 읽기 실패로 알린다`() {
        val first = volumes("a.7z.001")

        SevenZipInput.Numbered(listOf(first)).use { input ->
            val stream = input.stream()
            truncate(first)

            val e = assertThrows(LocalFailureException::class.java) { input.reportingReadFailure { stream.read(ByteArray(1)) } }

            assertEquals(FailureReason.ArchiveChangedWhileReading("a.7z.001"), e.reason)
        }
    }

    private fun truncate(file: File) = RandomAccessFile(file, "rw").use { it.setLength(0) }
}
