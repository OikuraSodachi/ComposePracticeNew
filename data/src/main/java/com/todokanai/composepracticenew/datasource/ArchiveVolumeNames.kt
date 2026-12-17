package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import java.io.File
import java.nio.file.NoSuchFileException

/** 지원하는 이름은 아래 형식별 함수가 역할을 주는 이름뿐이며 그 밖은 범위 밖이다. */
sealed interface ArchiveNameRole {

    val set: VolumeSet

    data class Entry(override val set: VolumeSet) : ArchiveNameRole

    data class LaterVolume(override val set: VolumeSet) : ArchiveNameRole
}

data class VolumeSet(val id: String, val folderName: String, val layout: VolumeLayout)

enum class VolumeLayout {
    /** 시작 파일 하나를 연다. 다른 볼륨이 있으면 읽는 라이브러리가 그 이름을 계산해 찾는다(단일 아카이브 포함). */
    SELF_LOCATING,

    /** 아카이브 하나를 바이트 단위로 자른 번호 볼륨(`.001`, `.002` …)이다. 이어 붙이면 원래 아카이브가 된다. */
    NUMBERED,
}

internal class MissingArchiveVolumeException(val archiveName: String, val volumeName: String) :
    LocalFailureException(FailureReason.MissingArchiveVolume(archiveName, volumeName))

private val RAR_PART = Regex("""(.*)\.part(\d+)\.rar""", RegexOption.IGNORE_CASE)

private val RAR_OLD_VOLUME = Regex("""(.*)\.r(\d{2})""", RegexOption.IGNORE_CASE)

private val ZIP_SPLIT_VOLUME = Regex("""(.*)\.z(\d{2,})""", RegexOption.IGNORE_CASE)

/** `.r99` 다음의 `.s00` 볼륨은 지원 범위 밖이다. */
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

/** `.zip`은 PKWARE 분할이면 내용 목록을 담은 마지막 볼륨이라 시작 파일로 연다. 번호 분할은 zip4j가 소문자 `.zip.###`만 알아보므로 소문자만 받는다. */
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

/**
 * 볼륨 번호와 확장자를 뺀 이름이 비면(숨김 표시 점으로 시작하는 `.zip` 등) 파일 이름을 그대로 써서, 이름이 비어 대상 디렉터리에 바로 풀리는 일이 없게 한다.
 */
private fun folderNameOf(base: String, fileName: String): String = base.ifEmpty { fileName }

internal fun numberedVolumesOf(first: File): List<File> {
    val prefix = first.name.dropLast(NUMBER_SUFFIX_LENGTH - 1)
    val volumes = generateSequence(1) { it + 1 }
        .map { File(first.parentFile, prefix + it.toString().padStart(NUMBER_SUFFIX_LENGTH - 1, '0')) }
        .takeWhile { it.isFile }
        .toList()
    if (volumes.isEmpty()) throw NoSuchFileException(first.path)
    val lastNumber = volumes.size
    val later = first.parentFile?.list()?.mapNotNull { name ->
        if (name.startsWith(prefix) && name.length == first.name.length) numberedVolumeNumberOf(name) else null
    }.orEmpty().filter { it > lastNumber }
    if (later.isNotEmpty()) {
        val missing = prefix + (lastNumber + 1).toString().padStart(NUMBER_SUFFIX_LENGTH - 1, '0')
        throw MissingArchiveVolumeException(first.name, missing)
    }
    return volumes
}

private const val NUMBER_SUFFIX_LENGTH = 4
