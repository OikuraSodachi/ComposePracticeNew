package com.todokanai.composepracticenew.datasource

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal fun zipWithShortZip64Field(file: File): File = file.also {
    ZipOutputStream(it.outputStream()).use { zos ->
        zos.putNextEntry(ZipEntry("a.txt").apply { extra = byteArrayOf(0x34, 0x00, 0x02, 0x00, 0x00, 0x00) })
        zos.write("x".toByteArray())
        zos.closeEntry()
    }
    val bytes = it.readBytes()
    val central = centralHeaderOffsetOf(bytes)
    val nameLength = shortAt(bytes, central + CENTRAL_NAME_LENGTH)
    bytes[central + CENTRAL_DISK_NUMBER_START] = 0xFF.toByte()
    bytes[central + CENTRAL_DISK_NUMBER_START + 1] = 0xFF.toByte()
    bytes[central + CENTRAL_NAME + nameLength] = ZIP64_TAG
    it.writeBytes(bytes)
}

private fun centralHeaderOffsetOf(bytes: ByteArray): Int =
    (0..bytes.size - CENTRAL_SIGNATURE.size).first { i -> CENTRAL_SIGNATURE.indices.all { bytes[i + it] == CENTRAL_SIGNATURE[it] } }

private fun shortAt(bytes: ByteArray, offset: Int): Int = (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

private val CENTRAL_SIGNATURE = byteArrayOf(0x50, 0x4B, 0x01, 0x02)
private const val CENTRAL_NAME_LENGTH = 28
private const val CENTRAL_DISK_NUMBER_START = 34
private const val CENTRAL_NAME = 46
private const val ZIP64_TAG: Byte = 0x01
