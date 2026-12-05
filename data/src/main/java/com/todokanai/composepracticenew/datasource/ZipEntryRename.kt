package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult

/**
 * 고치기 계획에 쓰는 ZIP 항목 하나.
 * @param info 목록 정보(원래 이름 그대로의 경로와 종류). 종류가 폴더이면 zip4j도 폴더로 다룬다
 * @param isUtf8Name 항목 헤더가 이름을 UTF-8로 표시하는지(general purpose bit 11)
 */
internal data class ZipRenameEntry(val info: ArchiveEntryInfo, val isUtf8Name: Boolean)

/**
 * 내용 보기의 [folderNames] 폴더에서 [key]로 고른 항목의 이름을 [newName]으로 바꾸는 zip4j 고치기를 정한다.
 * 고른 항목은 내용 보기와 같은 판정([selectedEntryPathsOf])으로 찾고, 각 항목의 원래 이름에서 그 폴더 바로 아래 자리의 이름만 바꾼다.
 * 이름을 적을 수 있는지와 겹친 자리의 처리는 옮기는 고치기의 공통 규칙([zipRelocationFailureOf]·[zipRelocationPlanOf])을 따르며, 덮어쓰기에서 파일은 교체하고 종류가 엇갈리면 실패한다.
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
): IoResult<ZipEditPlan> {
    val depth = folderNames.size
    val infos = entries.map { it.info }
    val segments = infos.map { extractionSegmentsOf(it.path) }
    val selected = selectedEntryPathsOf(infos, folderNames, setOf(key)).keys
    // 키는 같은 목록(식별값을 확인했다)에서 읽었고 풀 수 없는 경로 항목은 메뉴에 없다 — 여기 닿았다면 구현 오류다
    require(selected.isNotEmpty()) { "목록에 없는 키로 이름을 바꿀 수 없다" }
    require(selected.all { segments[it] != null }) { "압축 해제 위치 밖을 가리키는 항목은 이름을 바꿀 수 없다" }
    if (selected.all { segments[it]!![depth] == newName }) return IoResult.Success(ZipEditPlan(emptyList()))

    val relocation = ZipRelocation(
        selected = selected,
        newSegments = selected.associateWith { segments[it]!!.toMutableList().also { s -> s[depth] = newName }.toList() },
        newPaths = selected.associateWith { renamedPathOf(infos[it].path, depth, newName) },
        depth = depth,
        addedText = newName,
    )
    zipRelocationFailureOf(relocation, entries, archiveName)?.let { return it }
    val newPrefix = folderNames + newName
    val nameTaken = entries.indices.any { it !in selected && segments[it]?.let { s -> s.size > depth && s.subList(0, depth + 1) == newPrefix } == true }
    if (nameTaken && !overwrite) return IoResult.ItemFailed(FailureReason.NameTaken(newName))
    return zipRelocationPlanOf(relocation, segments, infos, archiveName, OverwritingResolver)
}

/** 덮어쓰기를 확인한 이름 변경의 겹친 자리 처리. 파일은 교체하고, 종류가 엇갈리면 실패한다. */
private object OverwritingResolver : ZipOverlapResolver {
    override fun replacesFile(place: List<String>): Boolean = true
    override fun skipsKindMismatch(place: List<String>): Boolean = false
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
    val kept = segmentTokenIndicesOf(tokens)
    tokens[kept[depth]] = newName
    return tokens.joinToString("/")
}
