package com.todokanai.composepracticenew.datasource

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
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

internal fun zipWithCompressionMethod(file: File, method: Byte): File = file.also {
    ZipOutputStream(it.outputStream()).use { zos ->
        zos.putNextEntry(ZipEntry("a.txt"))
        zos.closeEntry()
    }
    val bytes = it.readBytes()
    bytes[centralHeaderOffsetOf(bytes) + CENTRAL_COMPRESSION_METHOD] = method
    it.writeBytes(bytes)
}

internal fun zipWithOnlyEndRecord(file: File, entryCount: Byte): File = file.also {
    ZipOutputStream(it.outputStream()).close()
    val bytes = it.readBytes()
    bytes[END_RECORD_ENTRY_COUNT] = entryCount
    it.writeBytes(bytes)
}

internal fun withListingOffset(zip: ByteArray, offset: Int): ByteArray = zip.also {
    ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(it.size - END_RECORD_BYTES + END_RECORD_LISTING_OFFSET, offset)
}

internal fun zipWithZip64EndRecordSize(file: File, recordSize: Long): File = file.also {
    ZipOutputStream(it.outputStream()).use { zos ->
        zos.putNextEntry(ZipEntry("a.txt"))
        zos.write("x".toByteArray())
        zos.closeEntry()
    }
    val bytes = it.readBytes()
    val endRecord = bytes.size - END_RECORD_BYTES
    it.writeBytes(bytes.copyOfRange(0, endRecord) + zip64RecordsOf(bytes, recordSize, count = 1) + bytes.copyOfRange(endRecord, bytes.size))
}

internal fun zipWithZip64EntryCount(file: File, names: List<String>, count: Int): File = file.also {
    ZipOutputStream(it.outputStream()).use { zos -> names.forEach { name -> zos.putNextEntry(ZipEntry(name)); zos.closeEntry() } }
    val bytes = it.readBytes()
    val endRecord = bytes.size - END_RECORD_BYTES
    val maskedEndRecord = bytes.copyOfRange(endRecord, bytes.size).also { record -> record.fill(0xFF.toByte(), END_RECORD_ENTRY_COUNT_ON_DISK, END_RECORD_COMMENT_LENGTH) }
    it.writeBytes(bytes.copyOfRange(0, endRecord) + zip64RecordsOf(bytes, ZIP64_RECORD_SIZE, count.toLong()) + maskedEndRecord)
}

internal fun zipWithRepeatedLastRecord(file: File): File = file.also {
    ZipOutputStream(it.outputStream()).use { zos -> zos.putNextEntry(ZipEntry("a.txt")); zos.write("x".toByteArray()); zos.closeEntry() }
    val bytes = it.readBytes()
    val central = centralHeaderOffsetOf(bytes)
    val endRecord = bytes.size - END_RECORD_BYTES
    val zip = bytes.copyOfRange(0, endRecord) + bytes.copyOfRange(central, bytes.size)
    ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN).putInt(zip.size - END_RECORD_BYTES + END_RECORD_LISTING_SIZE, 2 * (endRecord - central))
    it.writeBytes(zip.also { repeated -> putEndRecordCount(repeated, 2) })
}

internal fun zipWithEndRecordCount(file: File, names: List<String>, count: Int): File = file.also {
    ZipOutputStream(it.outputStream()).use { zos -> names.forEach { name -> zos.putNextEntry(ZipEntry(name)); zos.closeEntry() } }
    it.writeBytes(it.readBytes().also { bytes -> putEndRecordCount(bytes, count) })
}

internal fun zipWithWrappedEntryCount(file: File, entryCount: Int): File = file.also {
    ZipOutputStream(it.outputStream().buffered()).use { zos -> repeat(entryCount) { i -> zos.putNextEntry(ZipEntry("$i.txt")); zos.closeEntry() } }
    val bytes = it.readBytes()
    val endRecord = bytes.size - END_RECORD_BYTES
    val withoutZip64 = bytes.copyOfRange(0, endRecord - ZIP64_END_RECORD_BYTES - ZIP64_LOCATOR_BYTES) + bytes.copyOfRange(endRecord, bytes.size)
    it.writeBytes(withoutZip64.also { zip -> putEndRecordCount(zip, entryCount % ENTRY_COUNT_MODULUS) })
}

internal fun zipWithBytesAfterListing(file: File, extra: ByteArray): File = file.also {
    ZipOutputStream(it.outputStream()).use { zos -> zos.putNextEntry(ZipEntry("a.txt")); zos.closeEntry() }
    val bytes = it.readBytes()
    val endRecord = bytes.size - END_RECORD_BYTES
    val zip = bytes.copyOfRange(0, endRecord) + extra + bytes.copyOfRange(endRecord, bytes.size)
    val listingBytes = endRecord - centralHeaderOffsetOf(bytes) + extra.size
    ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN).putInt(zip.size - END_RECORD_BYTES + END_RECORD_LISTING_SIZE, listingBytes)
    it.writeBytes(zip)
}

private fun zip64RecordsOf(bytes: ByteArray, recordSize: Long, count: Long): ByteArray {
    val central = centralHeaderOffsetOf(bytes)
    val endRecord = bytes.size - END_RECORD_BYTES
    return ByteBuffer.allocate(ZIP64_END_RECORD_BYTES + ZIP64_LOCATOR_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(ZIP64_END_RECORD_SIGNATURE).putLong(recordSize)
        .putShort(ZIP64_VERSION).putShort(ZIP64_VERSION)
        .putInt(0).putInt(0)
        .putLong(count).putLong(count)
        .putLong((endRecord - central).toLong()).putLong(central.toLong())
        .putInt(ZIP64_LOCATOR_SIGNATURE).putInt(0).putLong(endRecord.toLong()).putInt(1)
        .array()
}

private fun putEndRecordCount(bytes: ByteArray, count: Int) {
    val endRecord = bytes.size - END_RECORD_BYTES
    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(endRecord + END_RECORD_ENTRY_COUNT_ON_DISK, count.toShort())
        .putShort(endRecord + END_RECORD_ENTRY_COUNT, count.toShort())
}

private fun centralHeaderOffsetOf(bytes: ByteArray): Int =
    (0..bytes.size - CENTRAL_SIGNATURE.size).first { i -> CENTRAL_SIGNATURE.indices.all { bytes[i + it] == CENTRAL_SIGNATURE[it] } }

private fun shortAt(bytes: ByteArray, offset: Int): Int = (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

private val CENTRAL_SIGNATURE = byteArrayOf(0x50, 0x4B, 0x01, 0x02)
private const val CENTRAL_COMPRESSION_METHOD = 10
private const val CENTRAL_NAME_LENGTH = 28
private const val CENTRAL_DISK_NUMBER_START = 34
private const val CENTRAL_NAME = 46
private const val ZIP64_TAG: Byte = 0x01
internal const val END_RECORD_BYTES = 22
private const val END_RECORD_ENTRY_COUNT_ON_DISK = 8
private const val END_RECORD_ENTRY_COUNT = 10
private const val END_RECORD_LISTING_SIZE = 12
private const val END_RECORD_LISTING_OFFSET = 16
private const val END_RECORD_COMMENT_LENGTH = 20
private const val ENTRY_COUNT_MODULUS = 65536
private const val ZIP64_END_RECORD_BYTES = 56
internal const val ZIP64_LOCATOR_BYTES = 20
private const val ZIP64_RECORD_SIZE = 44L
private const val ZIP64_END_RECORD_SIGNATURE = 0x06064B50
private const val ZIP64_LOCATOR_SIGNATURE = 0x07064B50
private const val ZIP64_VERSION: Short = 45
