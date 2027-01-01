package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import kotlinx.coroutines.CancellationException
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.FileHeader
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class ZipPasswordTest {

    private val dir: File = Files.createTempDirectory("zip-password-test").toFile()
    private val out = File(dir, "out")

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `비밀번호를 주면 파일 항목을 AES-256으로 암호화해 만든다`() {
        val zip = compressedZip(password = "secret")

        val headers = ZipFile(zip).fileHeaders
        val file = headers.single { !it.isDirectory }
        assertTrue(file.isEncrypted)
        assertEquals(EncryptionMethod.AES, file.encryptionMethod)
        assertEquals(AesKeyStrength.KEY_STRENGTH_256, file.aesExtraDataRecord.aesKeyStrength)
        assertFalse(headers.single { it.isDirectory }.isEncrypted)
    }

    @Test
    fun `비밀번호 없이 만든 ZIP은 암호화하지 않고 풀 때 묻지 않는다`() {
        val zip = compressedZip(password = null)
        val asked = mutableListOf<ArchivePasswordPrompt>()

        extract(zip, session(asked))

        assertFalse(ZipFile(zip).isEncrypted)
        assertEquals(emptyList<ArchivePasswordPrompt>(), asked)
        assertEquals(CONTENT, File(out, "dir/a.txt").readText())
    }

    @Test
    fun `맞는 비밀번호를 받으면 한 번만 묻고 그대로 푼다`() {
        val zip = compressedZip(password = "secret")
        val asked = mutableListOf<ArchivePasswordPrompt>()

        extract(zip, session(asked, "secret"))

        assertEquals(listOf(ArchivePasswordPrompt.FIRST), asked)
        assertEquals(CONTENT, File(out, "dir/a.txt").readText())
    }

    @Test
    fun `틀린 비밀번호를 받으면 틀렸다고 다시 묻고 맞는 비밀번호로 푼다`() {
        val zip = compressedZip(password = "secret")
        val asked = mutableListOf<ArchivePasswordPrompt>()

        extract(zip, session(asked, "wrong", "secret"))

        assertEquals(listOf(ArchivePasswordPrompt.FIRST, ArchivePasswordPrompt.WRONG), asked)
        assertEquals(CONTENT, File(out, "dir/a.txt").readText())
    }

    @Test
    fun `ZipCrypto 항목도 틀린 비밀번호는 다시 묻고 맞는 비밀번호로 푼다`() {
        val zip = zipOf(listOf("a.txt" to "secret"), EncryptionMethod.ZIP_STANDARD)
        val asked = mutableListOf<ArchivePasswordPrompt>()

        extract(zip, session(asked, "wrong", "secret"))

        assertEquals(ArchivePasswordPrompt.FIRST, asked.first())
        assertNotEquals(ArchivePasswordPrompt.FIRST, asked[1])
        assertEquals(CONTENT, File(out, "a.txt").readText())
    }

    @Test
    fun `AES 항목의 내용 손상이 압축 해제 오류로 드러나도 틀렸거나 손상이라고 다시 묻는다`() {
        val zip = deflatedAesZip().also(::corruptFirstBlockType)
        val asked = mutableListOf<ArchivePasswordPrompt>()

        assertThrows(CancellationException::class.java) { extract(zip, session(asked, "secret", "secret")) }

        assertEquals(listOf(ArchivePasswordPrompt.FIRST, ArchivePasswordPrompt.WRONG_OR_DAMAGED, ArchivePasswordPrompt.WRONG_OR_DAMAGED), asked)
        assertFalse(File(out, "a.txt").exists())
    }

    @Test
    fun `내용이 손상된 AES 항목은 틀렸거나 손상이라고 다시 묻는다`() {
        val zip = zipOf(listOf("a.txt" to "secret"), EncryptionMethod.AES).also(::corruptLastDataByte)
        val asked = mutableListOf<ArchivePasswordPrompt>()

        assertThrows(CancellationException::class.java) { extract(zip, session(asked, "secret", "secret")) }

        assertEquals(listOf(ArchivePasswordPrompt.FIRST, ArchivePasswordPrompt.WRONG_OR_DAMAGED, ArchivePasswordPrompt.WRONG_OR_DAMAGED), asked)
        assertFalse(File(out, "a.txt").exists())
    }

    @Test
    fun `비밀번호 질문에서 취소하면 그 항목의 파일을 만들지 않는다`() {
        val zip = compressedZip(password = "secret")

        assertThrows(CancellationException::class.java) { extract(zip, session(mutableListOf())) }

        assertFalse(File(out, "dir/a.txt").exists())
    }

    @Test
    fun `비밀번호를 확인하며 읽는 동안 진행을 보고하고 그 보고에서 취소되면 출력을 만들지 않는다`() {
        val zip = compressedZip(password = "secret")
        val passwords = ArchivePasswordSession(ask = { ArchivePassword("secret") }, reportChecking = { throw CancellationException("확인 중 취소") })

        assertThrows(CancellationException::class.java) { extract(zip, passwords) }

        assertFalse(File(out, "dir/a.txt").exists())
    }

    @Test
    fun `항목마다 비밀번호가 다르면 다시 묻지 않고 확인한 비밀번호가 맞지 않는 항목에서 실패한다`() {
        val zip = zipOf(listOf("a.txt" to "first", "b.txt" to "second"), EncryptionMethod.AES)
        val asked = mutableListOf<ArchivePasswordPrompt>()

        assertThrows(IOException::class.java) { extract(zip, session(asked, "first", "second")) }

        assertEquals(listOf(ArchivePasswordPrompt.FIRST), asked)
        assertEquals(CONTENT, File(out, "a.txt").readText())
        assertFalse(File(out, "b.txt").exists())
    }

    @Test
    fun `비밀번호는 앞에 있는 0바이트 항목이 아니라 내용이 있는 항목을 풀어 보아 확인한다`() {
        val zip = zipOf(listOf("empty.txt" to "secret", "b.txt" to "secret"), EncryptionMethod.AES, contents = mapOf("empty.txt" to ""))
            .also { corruptLastDataByte(it, "b.txt") }
        val asked = mutableListOf<ArchivePasswordPrompt>()

        assertThrows(CancellationException::class.java) { extract(zip, session(asked, "secret")) }

        assertEquals(listOf(ArchivePasswordPrompt.FIRST, ArchivePasswordPrompt.WRONG_OR_DAMAGED), asked)
        assertFalse(File(out, "empty.txt").exists())
    }

    @Test
    fun `항목을 열다 실패하면 다시 묻지 않고 작업이 실패한다`() {
        val zip = compressedZip(password = "secret")
        corruptLastLocalHeaderSignature(zip)
        val asked = mutableListOf<ArchivePasswordPrompt>()

        assertThrows(IOException::class.java) { extract(zip, session(asked, "secret", "secret")) }

        assertEquals(listOf(ArchivePasswordPrompt.FIRST), asked)
        assertFalse(File(out, "dir/a.txt").exists())
    }

    @Test
    fun `zip4j 2_11_6이 한글 비밀번호로 만든 AES ZIP을 푼다`() {
        val zip = Zip4j2116AesZip.writeTo(File(dir, "in.zip"))

        extract(zip, session(mutableListOf(), Zip4j2116AesZip.PASSWORD))

        assertEquals(Zip4j2116AesZip.CONTENT, File(out, Zip4j2116AesZip.ENTRY_NAME).readText())
    }

    @Test
    fun `ASCII 밖의 이름은 UTF-8로 쓰고 UTF-8 표시를 붙인다`() {
        val file = File(dir, "src/한글.txt").apply { parentFile!!.mkdirs(); writeText(CONTENT) }
        val zip = File(dir, "test.zip")

        ZipArchiveCompressor().write(listOf(ArchiveSource.Regular("한글.txt", file, file.length())), zip, null, ByteProgressTracker(file.length(), 1, onProgress = {}))

        val header = ZipFile(zip).use { it.fileHeaders.single() }
        assertTrue(header.isFileNameUTF8Encoded)
        assertEquals("한글.txt", header.fileName)
    }

    private fun compressedZip(password: String?): File {
        val source = File(dir, "src/dir").apply { mkdirs() }
        val file = File(source, "a.txt").apply { writeText(CONTENT) }
        val entries = listOf(ArchiveSource.Folder("dir"), ArchiveSource.Regular("dir/a.txt", file, file.length()))
        return File(dir, "test.zip").also { zip ->
            ZipArchiveCompressor().write(entries, zip, password?.let(::ArchivePassword), ByteProgressTracker(file.length(), 1, onProgress = {}))
        }
    }

    private fun zipOf(entries: List<Pair<String, String>>, method: EncryptionMethod, contents: Map<String, String> = emptyMap()): File =
        File(dir, "test.zip").also { zip ->
            entries.forEach { (name, password) ->
                val source = File(dir, "src/$name").apply { parentFile!!.mkdirs(); writeText(contents[name] ?: CONTENT) }
                ZipFile(zip, password.toCharArray()).use { zf ->
                    zf.addFile(source, ZipParameters().apply {
                        compressionMethod = CompressionMethod.STORE
                        isEncryptFiles = true
                        encryptionMethod = method
                        if (method == EncryptionMethod.AES) aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                    })
                }
            }
        }

    private fun deflatedAesZip(): File = File(dir, "test.zip").also { zip ->
        val source = File(dir, "src/a.txt").apply { parentFile!!.mkdirs(); writeText(LONG_CONTENT) }
        ZipFile(zip, "secret".toCharArray()).use { zf ->
            zf.addFile(source, ZipParameters().apply {
                compressionMethod = CompressionMethod.DEFLATE
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            })
        }
    }

    private fun corruptFirstBlockType(zip: File) {
        val header = ZipFile(zip).fileHeaders.first()
        val bytes = zip.readBytes()
        val at = dataStartOf(bytes, header) + AES_256_SALT_LENGTH + AES_VERIFIER_LENGTH
        bytes[at] = (bytes[at].toInt() xor FIRST_BLOCK_TYPE_FLIP).toByte()
        zip.writeBytes(bytes)
    }

    private fun corruptLastDataByte(zip: File, name: String? = null) {
        val header = ZipFile(zip).fileHeaders.let { headers -> name?.let { n -> headers.single { it.fileName == n } } ?: headers.first() }
        val bytes = zip.readBytes()
        val dataEnd = dataStartOf(bytes, header) + header.compressedSize.toInt()
        val at = dataEnd - AES_MAC_LENGTH - 1
        bytes[at] = (bytes[at].toInt() xor 0xFF).toByte()
        zip.writeBytes(bytes)
    }

    private fun dataStartOf(bytes: ByteArray, header: FileHeader): Int {
        val localHeaderStart = header.offsetLocalHeader.toInt()
        val nameLength = (bytes[localHeaderStart + 26].toInt() and 0xFF) or ((bytes[localHeaderStart + 27].toInt() and 0xFF) shl 8)
        val extraLength = (bytes[localHeaderStart + 28].toInt() and 0xFF) or ((bytes[localHeaderStart + 29].toInt() and 0xFF) shl 8)
        return localHeaderStart + 30 + nameLength + extraLength
    }

    private fun session(asked: MutableList<ArchivePasswordPrompt>, vararg answers: String): ArchivePasswordSession {
        val remaining = ArrayDeque(answers.map(::ArchivePassword))
        return ArchivePasswordSession(
            ask = { prompt -> asked += prompt; remaining.removeFirstOrNull() ?: throw CancellationException("질문에서 취소") },
            reportChecking = {},
        )
    }

    private fun corruptLastLocalHeaderSignature(zip: File) {
        val bytes = zip.readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val at = (0..bytes.size - 4).last { buffer.getInt(it) == LOCAL_HEADER_SIGNATURE }
        bytes[at] = 0
        zip.writeBytes(bytes)
    }

    private fun extract(zip: File, passwords: ArchivePasswordSession) = ByteProgressTracker(1, 2, onProgress = {}).let { tracker ->
        ZipArchiveExtractor().extract(zip.path, ArchiveEntryWriter(ExtractionRoot(out), UnexpectedConflictAsk, tracker, UnexpectedLeftoverDiscarder, {}), passwords, tracker, ExtractionScope.Whole)
    }

    private companion object {
        const val CONTENT = "password-protected-content"
        const val AES_MAC_LENGTH = 10
        const val AES_256_SALT_LENGTH = 16
        const val AES_VERIFIER_LENGTH = 2
        val LONG_CONTENT = "password-protected-content ".repeat(2000)
        const val FIRST_BLOCK_TYPE_FLIP = 0x02
        const val LOCAL_HEADER_SIGNATURE = 0x04034b50
    }
}
