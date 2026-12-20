package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult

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
    require(selected.isNotEmpty()) { "목록에 없는 키로 이름을 바꿀 수 없다" }
    require(selected.all { segments[it] != null }) { "압축 해제 위치 밖을 가리키는 항목은 이름을 바꿀 수 없다" }
    if (selected.all { segments[it]!![depth] == newName }) return IoResult.Success(ZipEditPlan(infos.map { ZipEntryEdit.Keep }))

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
    return zipRelocationPlanOf(relocation, segments, infos, OverwritingResolver)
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
