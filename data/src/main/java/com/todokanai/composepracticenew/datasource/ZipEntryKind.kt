package com.todokanai.composepracticenew.datasource

import net.lingala.zip4j.model.FileHeader

internal fun zipEntryKindOf(header: FileHeader): ArchiveEntryKind = when {
    isZipFolderEntry(header) -> if (header.uncompressedSize == 0L) ArchiveEntryKind.FOLDER else ArchiveEntryKind.FOLDER_WITH_CONTENT
    isZipSymlink(header.externalFileAttributes) -> ArchiveEntryKind.LINK
    else -> ArchiveEntryKind.FILE
}

internal fun isZipSymlink(externalAttributes: ByteArray?): Boolean =
    unixModeOf(externalAttributes)?.let(::isSymlinkMode) == true

private fun isZipFolderEntry(header: FileHeader): Boolean =
    header.fileName.endsWith('/') || hasFolderAttribute(header.externalFileAttributes) || isWindowsEmptyFolder(header)

private fun hasFolderAttribute(externalAttributes: ByteArray?): Boolean =
    dosAttributesOf(externalAttributes)?.let { (it and DOS_FOLDER_BIT) != 0 } == true ||
        unixModeOf(externalAttributes)?.let(::isDirectoryMode) == true

private fun dosAttributesOf(externalAttributes: ByteArray?): Int? =
    externalAttributes?.takeIf { it.size >= EXTERNAL_ATTRIBUTES_BYTES }?.let { it[0].toInt() and 0xFF }

private fun unixModeOf(externalAttributes: ByteArray?): Int? =
    externalAttributes?.takeIf { it.size >= EXTERNAL_ATTRIBUTES_BYTES }?.let { ((it[3].toInt() and 0xFF) shl 8) or (it[2].toInt() and 0xFF) }

private fun isWindowsEmptyFolder(header: FileHeader): Boolean =
    header.fileName.endsWith('\\') && header.uncompressedSize == 0L && header.compressedSize == 0L &&
        ((header.versionMadeBy shr 8) and 0xFF) in DOS_AND_WINDOWS_HOSTS

private const val EXTERNAL_ATTRIBUTES_BYTES = 4
private const val DOS_FOLDER_BIT = 0x10
private const val HOST_FAT = 0
private const val HOST_HPFS = 6
private const val HOST_NTFS = 10
private const val HOST_VFAT = 14
private val DOS_AND_WINDOWS_HOSTS = setOf(HOST_FAT, HOST_HPFS, HOST_NTFS, HOST_VFAT)
