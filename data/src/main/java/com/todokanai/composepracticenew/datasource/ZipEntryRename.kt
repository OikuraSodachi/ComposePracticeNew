package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OnNameTaken

internal data class ZipRenameEntry(val info: ArchiveEntryInfo, val isUtf8Name: Boolean)

internal suspend fun zipRenamePlanOf(
    entries: List<ZipRenameEntry>,
    folderPath: ArchiveFolderPath,
    key: ArchiveEntryKey.Placed,
    newName: String,
    onNameTaken: OnNameTaken,
    archiveName: String,
): IoResult<ZipEditPlan> {
    val depth = folderPath.names.size
    val selected = selectedEntryPathsOf(entries.map { it.info }, folderPath, setOf(key)).keys
    require(selected.isNotEmpty()) { "목록에 없는 키로 이름을 바꿀 수 없다" }

    val relocation = ZipRelocation(
        entries = zipRelocationEntriesOf(entries, selected) {
            ZipEntryDestination(segments = it.segments.toMutableList().also { s -> s[depth] = newName }.toList(), path = renamedPathOf(it, depth, newName))
        },
        targetFolderDepth = depth,
        addedText = newName,
    )
    if (relocation.moving.all { it.entry.segments[depth] == newName }) return IoResult.Success(ZipEditPlan(entries.map { ZipEntryEdit.Keep }))
    zipRelocationFailureOf(relocation, archiveName)?.let { return it }
    val nameTaken = existingUnderTopsOf(relocation).isNotEmpty()
    if (nameTaken) {
        when (onNameTaken) {
            OnNameTaken.FAIL -> return IoResult.ItemFailed(FailureReason.NameTaken(newName))
            OnNameTaken.OVERWRITE -> Unit
        }
    }
    return zipRelocationPlanOf(relocation, OverwritingResolver)
}

private object OverwritingResolver : ZipOverlapResolver {
    override suspend fun fileOverlapChoice(placeFromRoot: List<String>): ConflictChoice = ConflictChoice.PROCEED
    override suspend fun kindMismatchChoice(placeFromRoot: List<String>): KindMismatchChoice = KindMismatchChoice.FAIL
}

private fun renamedPathOf(entry: PlacedZipEntry, depth: Int, newName: String): String {
    val tokens = entry.tokens.toMutableList()
    val kept = entry.segmentTokenIndices
    require(kept.size > depth) { "바꿀 자리보다 세그먼트가 많아야 한다: ${entry.info.path}" }
    tokens[kept[depth]] = newName
    return tokens.joinToString("/")
}
