package com.todokanai.composepracticenew.datasource

import net.lingala.zip4j.model.FileHeader

internal fun zipEntryKindOf(header: FileHeader): ArchiveEntryKind = when {
    isZipFolderEntry(header) -> ArchiveEntryKind.FOLDER
    isZipSymlink(header.externalFileAttributes) -> ArchiveEntryKind.LINK
    else -> ArchiveEntryKind.FILE
}

internal fun isZipSymlink(externalAttributes: ByteArray?): Boolean {
    if (externalAttributes == null || externalAttributes.size < 4) return false
    val unixMode = ((externalAttributes[3].toInt() and 0xFF) shl 8) or (externalAttributes[2].toInt() and 0xFF)
    return isSymlinkMode(unixMode)
}

private fun isZipFolderEntry(header: FileHeader): Boolean =
    header.fileName.endsWith('/') || hasFolderAttribute(header.externalFileAttributes) || isWindowsEmptyFolder(header)

private fun hasFolderAttribute(externalAttributes: ByteArray?): Boolean {
    if (externalAttributes == null || externalAttributes.size < 4) return false
    return (externalAttributes[0].toInt() and DOS_FOLDER_BIT) != 0 || (externalAttributes[3].toInt() and UNIX_FOLDER_BIT) != 0
}

private fun isWindowsEmptyFolder(header: FileHeader): Boolean =
    header.fileName.endsWith('\\') && header.uncompressedSize == 0L && header.compressedSize == 0L &&
        ((header.versionMadeBy shr 8) and 0xFF) in DOS_AND_WINDOWS_HOSTS

private const val DOS_FOLDER_BIT = 0x10
private const val UNIX_FOLDER_BIT = 0x40
private const val HOST_FAT = 0
private const val HOST_HPFS = 6
private const val HOST_NTFS = 10
private const val HOST_VFAT = 14
private val DOS_AND_WINDOWS_HOSTS = setOf(HOST_FAT, HOST_HPFS, HOST_NTFS, HOST_VFAT)
