package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult

internal data class ZipRenameEntry(val info: ArchiveEntryInfo, val isUtf8Name: Boolean)

internal fun zipRenamePlanOf(
    entries: List<ZipRenameEntry>,
    folderNames: List<String>,
    key: ArchiveEntryKey.Placed,
    newName: String,
    overwrite: Boolean,
    archiveName: String,
): IoResult<ZipEditPlan> {
    val depth = folderNames.size
    val infos = entries.map { it.info }
    val placed = placedZipEntriesOf(infos)
    val selected = selectedEntryPathsOf(infos, folderNames, setOf(key)).keys
    require(selected.isNotEmpty()) { "목록에 없는 키로 이름을 바꿀 수 없다" }
    val renaming = placed.filter { it.index in selected }
    if (renaming.all { it.segments[depth] == newName }) return IoResult.Success(ZipEditPlan(infos.map { ZipEntryEdit.Keep }))

    val relocation = ZipRelocation(
        selected = selected,
        newSegments = renaming.associate { it.index to it.segments.toMutableList().also { s -> s[depth] = newName }.toList() },
        newPaths = renaming.associate { it.index to renamedPathOf(it, depth, newName) },
        targetFolderDepth = depth,
        addedText = newName,
    )
    zipRelocationFailureOf(relocation, entries, archiveName)?.let { return it }
    val nameTaken = existingUnderTopsOf(relocation, placed).isNotEmpty()
    if (nameTaken && !overwrite) return IoResult.ItemFailed(FailureReason.NameTaken(newName))
    return zipRelocationPlanOf(relocation, placed, infos, OverwritingResolver)
}

private object OverwritingResolver : ZipOverlapResolver {
    override fun fileOverlapChoice(placeFromRoot: List<String>): ConflictChoice = ConflictChoice.PROCEED
    override fun kindMismatchChoice(placeFromRoot: List<String>): KindMismatchChoice = KindMismatchChoice.FAIL
}

private fun renamedPathOf(entry: PlacedZipEntry, depth: Int, newName: String): String {
    val tokens = entry.tokens.toMutableList()
    val kept = entry.segmentTokenIndices
    require(kept.size > depth) { "바꿀 자리보다 세그먼트가 많아야 한다: ${entry.info.path}" }
    tokens[kept[depth]] = newName
    return tokens.joinToString("/")
}
