package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import java.io.File
import java.nio.file.NoSuchFileException

sealed interface ArchiveNameRole {

    val set: VolumeSet

    data class Entry(override val set: VolumeSet) : ArchiveNameRole

    data class LaterVolume(override val set: VolumeSet) : ArchiveNameRole
}

data class VolumeSet(val id: String, val folderName: String, val layout: VolumeLayout)

enum class VolumeLayout {
    SELF_LOCATING,

    NUMBERED,
}

internal class MissingArchiveVolumeException(val archiveName: String, val volumeName: String) :
    LocalFailureException(FailureReason.MissingArchiveVolume(archiveName, volumeName))

private val RAR_PART = Regex("""(.*)\.part(\d+)\.rar""", RegexOption.IGNORE_CASE)

private val RAR_OLD_VOLUME = Regex("""(.*)\.r(\d{2})""", RegexOption.IGNORE_CASE)

private val ZIP_SPLIT_VOLUME = Regex("""(.*)\.z(\d{2,})""", RegexOption.IGNORE_CASE)

internal fun rarNameRoleOf(fileName: String): ArchiveNameRole? {
    RAR_PART.matchEntire(fileName)?.let { match ->
        val (base, number) = match.destructured
        return roleOf(VolumeSet("$base.part.rar", folderNameOf(base, fileName), VolumeLayout.SELF_LOCATING), number.toInt() == 1)
    }
    RAR_OLD_VOLUME.matchEntire(fileName)?.let { match ->
        val base = match.groupValues[1]
        return ArchiveNameRole.LaterVolume(VolumeSet("$base.rar", folderNameOf(base, fileName), VolumeLayout.SELF_LOCATING))
    }
    return singleFileRoleOf(fileName, ".rar")
}

internal fun zipNameRoleOf(fileName: String): ArchiveNameRole? {
    numberedRoleOf(fileName, ".zip", ignoreCase = false)?.let { return it }
    ZIP_SPLIT_VOLUME.matchEntire(fileName)?.let { match ->
        val base = match.groupValues[1]
        return ArchiveNameRole.LaterVolume(VolumeSet("$base.zip", folderNameOf(base, fileName), VolumeLayout.SELF_LOCATING))
    }
    return singleFileRoleOf(fileName, ".zip")
}

internal fun sevenZipNameRoleOf(fileName: String): ArchiveNameRole? =
    numberedRoleOf(fileName, ".7z", ignoreCase = true) ?: singleFileRoleOf(fileName, ".7z")

internal fun singleFileRoleOf(fileName: String, extension: String): ArchiveNameRole? {
    if (!fileName.endsWith(extension, ignoreCase = true)) return null
    val base = fileName.dropLast(extension.length)
    return ArchiveNameRole.Entry(VolumeSet("$base${extension.lowercase()}", folderNameOf(base, fileName), VolumeLayout.SELF_LOCATING))
}

private fun numberedRoleOf(fileName: String, extension: String, ignoreCase: Boolean): ArchiveNameRole? {
    val number = numberedVolumeNumberOf(fileName) ?: return null
    val archiveName = fileName.dropLast(NUMBER_SUFFIX_LENGTH)
    if (!archiveName.endsWith(extension, ignoreCase)) return null
    val base = archiveName.dropLast(extension.length)
    return roleOf(VolumeSet("$base${extension.lowercase()}.###", folderNameOf(base, fileName), VolumeLayout.NUMBERED), number == 1)
}

private fun numberedVolumeNumberOf(fileName: String): Int? {
    if (fileName.length <= NUMBER_SUFFIX_LENGTH || fileName[fileName.length - NUMBER_SUFFIX_LENGTH] != '.') return null
    val digits = fileName.takeLast(NUMBER_SUFFIX_LENGTH - 1)
    return if (digits.all { it in '0'..'9' }) digits.toInt() else null
}

private fun roleOf(set: VolumeSet, isEntry: Boolean): ArchiveNameRole =
    if (isEntry) ArchiveNameRole.Entry(set) else ArchiveNameRole.LaterVolume(set)

private fun folderNameOf(base: String, fileName: String): String = base.ifEmpty { fileName }

internal fun numberedVolumesOf(first: File, listChildren: (File) -> List<File> = ::childFilesOf): List<File> {
    val prefix = first.name.dropLast(NUMBER_SUFFIX_LENGTH - 1)
    val volumes = generateSequence(1) { it + 1 }
        .map { File(first.parentFile, prefix + it.toString().padStart(NUMBER_SUFFIX_LENGTH - 1, '0')) }
        .takeWhile { it.isFile }
        .toList()
    if (volumes.isEmpty()) throw NoSuchFileException(first.path)
    val lastNumber = volumes.size
    val folder = first.absoluteFile.parentFile!!
    val later = childFilesOrFailure(folder, folder.name, listChildren).map { it.name }.mapNotNull { name ->
        if (name.startsWith(prefix) && name.length == first.name.length) numberedVolumeNumberOf(name) else null
    }.filter { it > lastNumber }
    if (later.isNotEmpty()) {
        val missing = prefix + (lastNumber + 1).toString().padStart(NUMBER_SUFFIX_LENGTH - 1, '0')
        throw MissingArchiveVolumeException(first.name, missing)
    }
    return volumes
}

private const val NUMBER_SUFFIX_LENGTH = 4
