package com.todokanai.composepracticenew.datasource

import net.lingala.zip4j.model.FileHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ZipEntryKindTest {

    @Test
    fun `내용이 있고 이름이 역슬래시로 끝나는 항목은 만든 시스템과 관계없이 파일이다`() {
        listOf(DOS, UNIX, NTFS).forEach { host ->
            assertEquals(ArchiveEntryKind.FILE, zipEntryKindOf(header("x\\", host, size = 4, compressedSize = 6)))
        }
    }

    @Test
    fun `이름이 역슬래시로 끝나는 빈 항목은 DOS·Windows에서 만든 것만 폴더다`() {
        listOf(DOS, HPFS, NTFS, VFAT).forEach { host -> assertEquals(ArchiveEntryKind.FOLDER, zipEntryKindOf(header("x\\", host))) }

        assertEquals(ArchiveEntryKind.FILE, zipEntryKindOf(header("x\\", UNIX)))
    }

    @Test
    fun `압축한 내용이나 암호화 정보가 있는 0바이트 항목은 이름이 역슬래시로 끝나도 파일이다`() {
        assertEquals(ArchiveEntryKind.FILE, zipEntryKindOf(header("x\\", DOS, size = 0, compressedSize = 12)))
    }

    @Test
    fun `이름이 슬래시로 끝나거나 폴더 속성이 있으면 폴더다`() {
        assertEquals(ArchiveEntryKind.FOLDER, zipEntryKindOf(header("d/", UNIX)))
        assertEquals(ArchiveEntryKind.FOLDER, zipEntryKindOf(header("d", DOS, attributes = DOS_FOLDER)))
        assertEquals(ArchiveEntryKind.FOLDER, zipEntryKindOf(header("d", UNIX, attributes = UNIX_FOLDER)))
        assertEquals(ArchiveEntryKind.FOLDER, zipEntryKindOf(header("x\\", UNIX, attributes = UNIX_FOLDER)))
    }

    @Test
    fun `폴더 항목에 내용이 있으면 압축을 푼 크기로만 가려 내용이 있는 폴더로 본다`() {
        assertEquals(ArchiveEntryKind.FOLDER_WITH_CONTENT, zipEntryKindOf(header("d/", UNIX, size = 4, compressedSize = 6)))
        assertEquals(ArchiveEntryKind.FOLDER_WITH_CONTENT, zipEntryKindOf(header("d", DOS, size = 4, compressedSize = 4, attributes = DOS_FOLDER)))
        assertEquals(ArchiveEntryKind.FOLDER_WITH_CONTENT, zipEntryKindOf(header("d", UNIX, size = 4, compressedSize = 4, attributes = UNIX_FOLDER)))
        assertEquals(ArchiveEntryKind.FOLDER, zipEntryKindOf(header("d/", UNIX, size = 0, compressedSize = 2)))
    }

    @Test
    fun `폴더와 비트가 겹치는 소켓과 블록 장치는 폴더가 아니다`() {
        listOf(UNIX_SOCKET, UNIX_BLOCK_DEVICE).forEach { attributes ->
            assertEquals(ArchiveEntryKind.FILE, zipEntryKindOf(header("s", UNIX, attributes = attributes)))
        }
    }

    @Test
    fun `이름이 역슬래시로 끝나는 링크는 링크다`() {
        assertEquals(ArchiveEntryKind.LINK, zipEntryKindOf(header("x\\", UNIX, size = 4, compressedSize = 4, attributes = UNIX_LINK)))
    }

    @Test
    fun `비밀번호는 이름이 역슬래시로 끝나는 암호화된 파일로도 확인한다`() {
        val file = header("x\\", UNIX, size = 4, compressedSize = 32).apply { isEncrypted = true }

        assertEquals(file, zipPasswordCheckEntryOf(listOf(file)))
        assertNull(zipPasswordCheckEntryOf(listOf(header("x\\", DOS))))
    }

    private fun header(name: String, host: Int, size: Long = 0, compressedSize: Long = 0, attributes: Int = 0) = FileHeader().apply {
        fileName = name
        versionMadeBy = (host shl 8) or 20
        uncompressedSize = size
        this.compressedSize = compressedSize
        externalFileAttributes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(attributes).array()
    }

    private companion object {
        const val DOS = 0
        const val UNIX = 3
        const val HPFS = 6
        const val NTFS = 10
        const val VFAT = 14
        const val DOS_FOLDER = 0x10
        const val UNIX_FOLDER = 0x41ED shl 16
        const val UNIX_SOCKET = 0xC1ED shl 16
        const val UNIX_BLOCK_DEVICE = 0x61A4 shl 16
        const val UNIX_LINK = 0xA1FF shl 16
    }
}
