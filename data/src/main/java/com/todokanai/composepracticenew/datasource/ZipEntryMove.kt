package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind

internal fun zipMovePlanOf(
    entries: List<ZipRenameEntry>,
    folderPath: ArchiveFolderPath,
    keys: Set<ArchiveEntryKey.Placed>,
    destination: ArchiveFolderPath,
    archiveName: String,
    ask: (WriteConflict) -> ConflictChoice,
): IoResult<ZipEditPlan> {
    val depth = folderPath.names.size
    val selected = selectedEntryPathsOf(entries.map { it.info }, folderPath, keys).keys
    require(selected.isNotEmpty()) { "목록에 없는 키로 항목을 옮길 수 없다" }
    require(destination != folderPath) { "고른 항목이 있는 폴더로 옮길 수 없다" }
    require(keys.none { it is ArchiveEntryKey.Folder && destination.isSameOrInside(folderPath.child(it.name)) }) { "고른 폴더 안으로 옮길 수 없다" }

    val relocation = ZipRelocation(
        entries = zipRelocationEntriesOf(entries, selected) {
            ZipEntryDestination(segments = destination.names + it.segments.drop(depth), path = movedPathOf(it, depth, destination))
        },
        targetFolderDepth = destination.names.size,
        addedText = destination.names.joinToString("/"),
    )
    zipRelocationFailureOf(relocation, archiveName)?.let { return it }
    return zipRelocationPlanOf(relocation, AskingResolver(archiveName, ask))
}

private class AskingResolver(private val archiveName: String, private val ask: (WriteConflict) -> ConflictChoice) : ZipOverlapResolver {

    override fun fileOverlapChoice(placeFromRoot: List<String>): ConflictChoice =
        ask(zipWriteConflictOf(placeFromRoot.joinToString("/"), archiveName, WriteConflictKind.File))

    override fun kindMismatchChoice(placeFromRoot: List<String>): KindMismatchChoice {
        ask(zipWriteConflictOf(placeFromRoot.joinToString("/"), archiveName, WriteConflictKind.TypeMismatch))
        return KindMismatchChoice.SKIP
    }
}

private fun movedPathOf(entry: PlacedZipEntry, depth: Int, destination: ArchiveFolderPath): String {
    val kept = entry.segmentTokenIndices
    require(kept.size > depth) { "옮길 앞부분보다 세그먼트가 많아야 한다: ${entry.info.path}" }
    return destination.names.joinToString("") { "$it/" } + entry.tokens.subList(kept[depth], entry.tokens.size).joinToString("/")
}
