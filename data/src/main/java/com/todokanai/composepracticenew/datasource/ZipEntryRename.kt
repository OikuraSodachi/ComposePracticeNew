package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.valueOr

/** ZIP 항목 경로의 길이 한도(UTF-8 바이트). 항목 헤더의 이름 길이 칸이 2바이트다. */
internal const val ZIP_ENTRY_PATH_LIMIT_BYTES = 0xFFFF

/**
 * 이름 변경 계획에 쓰는 ZIP 항목 하나.
 * @param info 목록 정보(원래 이름 그대로의 경로와 종류). 종류가 폴더이면 zip4j도 폴더로 다룬다
 * @param isUtf8Name 항목 헤더가 이름을 UTF-8로 표시하는지(general purpose bit 11)
 */
internal data class ZipRenameEntry(val info: ArchiveEntryInfo, val isUtf8Name: Boolean)

/**
 * zip4j의 이름 기준 고치기에 넘길 값. 사본에 [removals]를 먼저 지우고 [renames]로 이름을 바꾼다.
 * @param removals zip4j `removeFiles`에 넘길 원래 이름. 이름이 정확히 같은 항목이 모두 지워진다
 * @param renames zip4j `renameFiles`에 넘길 원래 이름 → 새 이름. 원래 이름으로 시작하는 항목이 모두 바뀐다
 */
internal class ZipRenamePlan(val removals: List<String>, val renames: Map<String, String>) {
    /** 바꿀 것이 없으면(새 이름이 지금 이름과 같다) true. */
    val isEmpty: Boolean get() = removals.isEmpty() && renames.isEmpty()
}

/**
 * 내용 보기의 [folderNames] 폴더에서 [key]로 고른 항목의 이름을 [newName]으로 바꾸는 zip4j 고치기를 정한다.
 * 고른 항목은 내용 보기와 같은 판정([selectedEntryPathsOf])으로 찾고, 각 항목의 원래 이름에서 그 폴더 바로 아래 자리의 이름만 바꾼다.
 * zip4j는 항목을 이름으로만 고른다(지우기는 이름이 같은 항목 전부, 이름 바꾸기는 그 이름으로 시작하는 항목 전부). 그래서 그 동작이 고른 항목과
 * 덮어쓸 항목에만 미치는지 실행 전에 확인하고, 다른 항목에도 미치면 아무것도 바꾸지 않고 [FailureReason.ArchiveEntriesNotIsolable]로 실패한다.
 * zip4j는 이름을 바꿀 때 헤더의 UTF-8 표시를 그대로 두므로, UTF-8 표시가 없는 항목의 이름에 ASCII 밖의 글자를 넣으면 실패한다 —
 * 표시대로 이름을 읽는 다른 도구에서 이름이 깨지지 않도록.
 * @param entries 압축 파일에 담긴 순서의 항목
 * @param folderNames 고른 항목이 있는 폴더의 이름들(루트부터)
 * @param key 고른 항목의 키. 압축 해제 위치 밖을 가리키는 경로 항목이 아니어야 한다
 * @param newName 새 이름
 * @param overwrite 같은 이름의 항목이 있을 때 덮어쓰거나 합치는지
 * @param archiveName 실패 원인에 담을 압축 파일 이름
 * @return 고치기 계획, 또는 압축 파일을 바꾸지 않는 실패
 */
internal fun zipRenamePlanOf(
    entries: List<ZipRenameEntry>,
    folderNames: List<String>,
    key: ArchiveEntryKey,
    newName: String,
    overwrite: Boolean,
    archiveName: String,
): IoResult<ZipRenamePlan> {
    val depth = folderNames.size
    val infos = entries.map { it.info }
    val segments = infos.map { extractionSegmentsOf(it.path) }
    val selected = selectedEntryPathsOf(infos, folderNames, setOf(key)).keys
    // 키는 같은 목록(식별값을 확인했다)에서 읽었고 풀 수 없는 경로 항목은 메뉴에 없다 — 여기 닿았다면 구현 오류다
    require(selected.isNotEmpty()) { "목록에 없는 키로 이름을 바꿀 수 없다" }
    require(selected.all { segments[it] != null }) { "압축 해제 위치 밖을 가리키는 항목은 이름을 바꿀 수 없다" }
    if (selected.all { segments[it]!![depth] == newName }) return IoResult.Success(ZipRenamePlan(emptyList(), emptyMap()))

    val newPaths = selected.associateWith { renamedPathOf(infos[it].path, depth, newName) }
    newPaths.values.firstOrNull { it.toByteArray(Charsets.UTF_8).size > ZIP_ENTRY_PATH_LIMIT_BYTES }?.let {
        return IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong(it, ZIP_ENTRY_PATH_LIMIT_BYTES))
    }
    if (!newName.isAscii() && selected.any { !entries[it].isUtf8Name }) {
        return IoResult.ItemFailed(FailureReason.ArchiveEntryNameEncodingUnsupported(archiveName))
    }
    val newSegments = selected.associateWith { segments[it]!!.toMutableList().also { s -> s[depth] = newName }.toList() }
    val newPrefix = folderNames + newName
    val existing = entries.indices.filter { it !in selected && segments[it]?.let { s -> s.size > depth && s.subList(0, depth + 1) == newPrefix } == true }
    if (existing.isNotEmpty() && !overwrite) return IoResult.ItemFailed(FailureReason.NameTaken(newName))

    val removed = overwrittenEntriesOf(selected, newSegments, existing, segments, infos).valueOr { return it }
    val renames = selected.associate { infos[it].path to newPaths.getValue(it) }
    val isolated = removalsAreIsolated(removed, infos) && renamesAreIsolated(renames, newPaths, removed, infos)
    if (!isolated) return IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(archiveName))
    return IoResult.Success(ZipRenamePlan(removed.map { infos[it].path }.distinct(), renames))
}

/**
 * 이름을 바꾼 뒤의 자리에서 기존 항목과 겹치는 것을 가려, 덮어써서 지울 기존 항목을 정한다.
 * 파일 자리에 기존 파일이 있으면 지우고, 폴더 자리에 기존 폴더가 있으면 그대로 둔다(합치기). 파일과 폴더가 같은 자리에 놓이게 되면 실패한다.
 * 폴더 항목 자리에 기존 폴더 항목이 있으면 실패한다 — 합치면 이름이 같은 폴더 항목이 둘 남고, zip4j는 폴더 항목 하나만 지울 수 없다(그 아래 항목까지 지운다).
 * @param selected 이름을 바꿀 항목 번호
 * @param newSegments 이름을 바꿀 항목의 바꾼 뒤 세그먼트
 * @param existing 새 이름 아래에 이미 있는 항목 번호
 * @param segments 항목별 세그먼트
 * @param infos 항목별 목록 정보
 * @return 지울 기존 항목 번호, 또는 [FailureReason.KindConflict]·[FailureReason.ArchiveFolderEntriesCollide]
 */
private fun overwrittenEntriesOf(
    selected: Set<Int>,
    newSegments: Map<Int, List<String>>,
    existing: List<Int>,
    segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
): IoResult<Set<Int>> {
    val existingAt = existing.groupBy { segments[it]!! }
    val existingFiles = existing.filter { !infos[it].isFolder }.mapTo(HashSet()) { segments[it]!! }
    val existingFolders = existing.flatMapTo(HashSet()) { properPrefixesOf(segments[it]!!) }
    val removed = HashSet<Int>()
    for (i in selected) {
        val target = newSegments.getValue(i)
        for (j in existingAt[target].orEmpty()) {
            if (infos[i].isFolder != infos[j].isFolder) return kindConflictAt(target)
            if (infos[i].isFolder) return IoResult.ItemFailed(FailureReason.ArchiveFolderEntriesCollide(target.joinToString("/")))
            removed += j
        }
        if (!infos[i].isFolder && target in existingFolders) return kindConflictAt(target)
        properPrefixesOf(target).firstOrNull { it in existingFiles }?.let { return kindConflictAt(it) }
    }
    return IoResult.Success(removed)
}

/**
 * 지울 항목의 이름으로 zip4j가 지우는 항목이 지울 항목뿐인지 판정한다. zip4j는 이름이 정확히 같은 항목을 모두 지운다.
 * 지울 항목은 파일뿐이라 '/'로 끝나지 않고, 그래서 그 아래 항목까지 지우는 폴더 지우기는 일어나지 않는다.
 * @param removed 지울 항목 번호
 * @param infos 항목별 목록 정보
 * @return 지울 항목의 이름을 다른 항목이 함께 쓰지 않으면 true
 */
private fun removalsAreIsolated(removed: Set<Int>, infos: List<ArchiveEntryInfo>): Boolean {
    val names = removed.mapTo(HashSet()) { infos[it].path }
    return infos.indices.none { it !in removed && infos[it].path in names }
}

/**
 * zip4j의 이름 바꾸기가 남은 모든 항목을 의도한 이름으로 바꾸는지 판정한다.
 * zip4j는 항목마다 그 원래 이름으로 시작하는 키 중 하나(어느 것인지는 정해지지 않는다)를 골라 키 자리를 값으로 바꾸고,
 * 키가 폴더 항목인데 값이 '/'로 끝나지 않으면 값에 '/'를 붙인다. 그래서 항목이 시작하는 모든 키가 같은 결과를 내고, 그 결과가 의도한 이름이어야 한다.
 * 고르지 않은 항목은 어떤 키로도 시작하지 않아야 한다.
 * @param renames 원래 이름 → 새 이름
 * @param newPaths 이름을 바꿀 항목별 의도한 새 이름
 * @param removed 먼저 지우는 항목 번호 — 이름 바꾸기 때는 없다
 * @param infos 항목별 목록 정보
 * @return 모든 항목이 의도대로 바뀌면 true
 */
private fun renamesAreIsolated(renames: Map<String, String>, newPaths: Map<Int, String>, removed: Set<Int>, infos: List<ArchiveEntryInfo>): Boolean {
    val folderKeys = newPaths.keys.filter { infos[it].isFolder }.mapTo(HashSet()) { infos[it].path }
    return infos.indices.filter { it !in removed }.all { index ->
        val path = infos[index].path
        val expected = newPaths[index]
        (1..path.length).all { length ->
            val prefix = path.substring(0, length)
            val value = renames[prefix] ?: return@all true
            val effective = if (prefix in folderKeys && !value.endsWith('/')) "$value/" else value
            effective + path.substring(length) == expected
        }
    }
}

/**
 * 원래 이름 [raw]에서 정규화한 세그먼트의 [depth]번째 자리의 이름을 [newName]으로 바꾼다. 나머지 글자(빈 자리, `.`, `..`, 끝의 '/')는 그대로 둔다.
 * 세그먼트는 [extractionSegmentsOf]와 같은 규칙으로 센다.
 * @param raw 원래 이름. [extractionSegmentsOf]가 [depth]보다 많은 세그먼트를 내는 이름이어야 한다
 * @param depth 바꿀 세그먼트 자리
 * @param newName 새 이름
 * @return 바꾼 이름
 */
private fun renamedPathOf(raw: String, depth: Int, newName: String): String {
    val tokens = raw.split('/').toMutableList()
    val kept = ArrayList<Int>()
    tokens.forEachIndexed { index, token ->
        when (token) {
            "", "." -> Unit
            ".." -> kept.removeAt(kept.lastIndex)
            else -> kept += index
        }
    }
    tokens[kept[depth]] = newName
    return tokens.joinToString("/")
}

/** [segments]의 진짜 앞부분들(길이 1부터 마지막 하나를 뺀 길이까지). */
private fun properPrefixesOf(segments: List<String>): List<List<String>> = (1 until segments.size).map { segments.subList(0, it) }

/** 파일과 폴더가 [segments] 자리에 함께 놓이게 되는 실패. */
private fun kindConflictAt(segments: List<String>): IoResult.ItemFailed = IoResult.ItemFailed(FailureReason.KindConflict(segments.joinToString("/")))

/** 폴더 항목이면 true. */
private val ArchiveEntryInfo.isFolder: Boolean get() = kind == ArchiveEntryKind.FOLDER

/** 모든 글자가 ASCII면 true. */
private fun String.isAscii(): Boolean = all { it.code < 0x80 }
