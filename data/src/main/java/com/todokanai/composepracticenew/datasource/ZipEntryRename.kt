package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult

/**
 * 고치기 계획에 쓰는 ZIP 항목 하나.
 * @param info 목록 정보(원래 이름 그대로의 경로와 종류). 종류가 폴더이면 zip4j도 폴더로 다룬다
 * @param isUtf8Name 항목 헤더가 이름을 UTF-8로 표시하는지(general purpose bit 11)
 */
internal data class ZipRenameEntry(val info: ArchiveEntryInfo, val isUtf8Name: Boolean)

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
        targetFolderDepth = depth,
        addedText = newName,
    )
    zipRelocationFailureOf(relocation, entries, archiveName)?.let { return it }
    val nameTaken = existingUnderTopsOf(relocation, segments).isNotEmpty()
    if (nameTaken && !overwrite) return IoResult.ItemFailed(FailureReason.NameTaken(newName))
    return zipRelocationPlanOf(relocation, segments, infos, archiveName, OverwritingResolver)
}

private object OverwritingResolver : ZipOverlapResolver {
    override fun fileOverlapChoice(placeFromRoot: List<String>): ConflictChoice = ConflictChoice.PROCEED
    override fun kindMismatchChoice(placeFromRoot: List<String>): KindMismatchChoice = KindMismatchChoice.FAIL
}

private fun renamedPathOf(raw: String, depth: Int, newName: String): String {
    val tokens = raw.split('/').toMutableList()
    val kept = requireNotNull(segmentTokenIndicesOf(tokens)) { "풀 수 없는 경로는 이름을 바꾸지 않는다: $raw" }
    require(kept.size > depth) { "바꿀 자리보다 세그먼트가 많아야 한다: $raw" }
    tokens[kept[depth]] = newName
    return tokens.joinToString("/")
}
