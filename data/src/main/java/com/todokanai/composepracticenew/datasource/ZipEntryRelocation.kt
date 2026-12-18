package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.valueOr

internal const val ZIP_ENTRY_PATH_LIMIT_BYTES = 0xFFFF

internal class ZipRelocation(
    val selected: Set<Int>,
    val newSegments: Map<Int, List<String>>,
    val newPaths: Map<Int, String>,
    val targetFolderDepth: Int,
    val addedText: String,
)

internal interface ZipOverlapResolver {

    fun fileOverlapChoice(placeFromRoot: List<String>): ConflictChoice

    fun kindMismatchChoice(placeFromRoot: List<String>): KindMismatchChoice
}

internal enum class KindMismatchChoice {
    SKIP,

    FAIL
}

internal fun zipRelocationFailureOf(relocation: ZipRelocation, entries: List<ZipRenameEntry>, archiveName: String): IoResult.Failure? {
    relocation.newPaths.values.firstOrNull { it.toByteArray(Charsets.UTF_8).size > ZIP_ENTRY_PATH_LIMIT_BYTES }?.let {
        return IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong(it, ZIP_ENTRY_PATH_LIMIT_BYTES))
    }
    if (!relocation.addedText.isAscii() && relocation.selected.any { !entries[it].isUtf8Name }) {
        return IoResult.ItemFailed(FailureReason.ArchiveEntryNameEncodingUnsupported(archiveName))
    }
    return null
}

internal fun zipRelocationPlanOf(
    relocation: ZipRelocation,
    segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
    archiveName: String,
    resolver: ZipOverlapResolver,
): IoResult<ZipEditPlan> {
    val selected = relocation.selected
    val existing = existingUnderTopsOf(relocation, segments)
    val resolved = resolvedOverlapsOf(relocation, existing, segments, infos, resolver).valueOr { return it }
    val moving = movingOf(selected, resolved.skippedPlaces, relocation.newSegments, infos)
    val mergedFolders = moving.filterTo(HashSet()) { i ->
        infos[i].isFolder && existing.any { segments[it] == relocation.newSegments.getValue(i) && infos[it].isFolder }
    }
    val steps = editStepsOf(moving, relocation.newPaths, resolved.replacedFiles, mergedFolders, segments, infos)
    val expected = infos.indices.map { i ->
        when (i) {
            in resolved.replacedFiles, in mergedFolders -> null
            in moving -> relocation.newPaths.getValue(i)
            else -> infos[i].path
        }
    }
    if (isolatedResultOf(steps, infos) != expected) return IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(archiveName))
    return IoResult.Success(ZipEditPlan(steps))
}

internal fun existingUnderTopsOf(relocation: ZipRelocation, segments: List<List<String>?>): List<Int> {
    val tops = relocation.selected.mapTo(HashSet()) { relocation.newSegments.getValue(it).subList(0, relocation.targetFolderDepth + 1) }
    return segments.indices.filter { it !in relocation.selected && segments[it]?.let { s -> s.size > relocation.targetFolderDepth && s.subList(0, relocation.targetFolderDepth + 1) in tops } == true }
}

private class ResolvedOverlaps(val replacedFiles: Set<Int>, val skippedPlaces: List<List<String>>)

private fun resolvedOverlapsOf(
    relocation: ZipRelocation,
    existing: List<Int>,
    segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
    resolver: ZipOverlapResolver,
): IoResult<ResolvedOverlaps> {
    if (existing.isEmpty()) return IoResult.Success(ResolvedOverlaps(emptySet(), emptyList()))
    val depth = relocation.targetFolderDepth
    val existingTops = existing.mapTo(HashSet()) { segments[it]!!.subList(0, depth + 1) }
    val movingAt = kindsAt(relocation.selected.map { relocation.newSegments.getValue(it) to infos[it].mergeKind }, depth)
    val existingAt = kindsAt(existing.map { segments[it]!! to infos[it].mergeKind }, depth)
    val replacedFiles = HashSet<Int>()
    val skippedPlaces = ArrayList<List<String>>()
    for ((place, moving) in movingAt.entries.sortedBy { it.key.size }) {
        if (place.subList(0, depth + 1) !in existingTops || skippedPlaces.any { place.startsWith(it) }) continue
        when (val action = mergeActionOf(moving, existingAt[place])) {
            MergeAction.Move, MergeAction.MergeInto -> Unit
            MergeAction.Replace ->
                if (resolver.fileOverlapChoice(place) == ConflictChoice.PROCEED) existing.filterTo(replacedFiles) { segments[it] == place } else skippedPlaces += place
            is MergeAction.KindMismatch ->
                if (resolver.kindMismatchChoice(place) == KindMismatchChoice.SKIP) skippedPlaces += place else return failureAt(action, place, depth)
            is MergeAction.LinkInvolved -> return failureAt(action, place, depth)
        }
    }
    return IoResult.Success(ResolvedOverlaps(replacedFiles, skippedPlaces))
}

private fun failureAt(action: MergeAction.Blocked, place: List<String>, depth: Int): IoResult.Failure =
    IoResult.ItemFailed(action.reasonAt(place.drop(depth).joinToString("/")))

private fun movingOf(selected: Set<Int>, skippedPlaces: List<List<String>>, newSegments: Map<Int, List<String>>, infos: List<ArchiveEntryInfo>): Set<Int> {
    if (skippedPlaces.isEmpty()) return selected
    val staying = selected.filter { i -> skippedPlaces.any { newSegments.getValue(i).startsWith(it) } }
    return selected.filterTo(HashSet()) { i ->
        i !in staying && !(infos[i].isFolder && staying.any { isRawAncestor(infos[i].path, infos[it].path) })
    }
}

private fun kindsAt(items: List<Pair<List<String>, MergeEntryKind>>, depth: Int): Map<List<String>, MergeEntryKind> {
    val kinds = HashMap<List<String>, MergeEntryKind>()
    items.forEach { (place, _) -> properPrefixesOf(place).filter { it.size > depth }.forEach { kinds[it] = MergeEntryKind.FOLDER } }
    items.forEach { (place, kind) -> kinds[place] = kind }
    return kinds
}

private fun editStepsOf(
    moving: Set<Int>,
    newPaths: Map<Int, String>,
    replacedFiles: Set<Int>,
    mergedFolders: Set<Int>,
    segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
): List<ZipEditStep> {
    val deferred = moving.filter { a -> a !in mergedFolders && mergedFolders.any { m -> isRawAncestor(infos[a].path, infos[m].path) } }.toSet()
    val leveled = mergedFolders + deferred
    val steps = ArrayList<ZipEditStep>()
    steps.addRemove(replacedFiles.map { infos[it].path })
    steps.addRename((moving - leveled).associate { infos[it].path to newPaths.getValue(it) })
    leveled.groupBy { segments[it]!!.size }.toSortedMap(reverseOrder()).values.forEach { level ->
        steps.addRemove(level.filter { it in mergedFolders }.map { infos[it].path })
        steps.addRename(level.filter { it in deferred }.associate { infos[it].path to newPaths.getValue(it) })
    }
    return steps
}

private fun isRawAncestor(ancestor: String, descendant: String): Boolean = ancestor != descendant && descendant.startsWith(ancestor)

private fun MutableList<ZipEditStep>.addRemove(names: List<String>) {
    if (names.isNotEmpty()) add(ZipEditStep.Remove(names.distinct()))
}

private fun MutableList<ZipEditStep>.addRename(names: Map<String, String>) {
    if (names.isNotEmpty()) add(ZipEditStep.Rename(names))
}

private fun properPrefixesOf(segments: List<String>): List<List<String>> = (1 until segments.size).map { segments.subList(0, it) }

internal fun List<String>.startsWith(prefix: List<String>): Boolean = size >= prefix.size && subList(0, prefix.size) == prefix

private val ArchiveEntryInfo.mergeKind: MergeEntryKind
    get() = when (kind) {
        ArchiveEntryKind.FOLDER -> MergeEntryKind.FOLDER
        ArchiveEntryKind.FILE -> MergeEntryKind.FILE
        ArchiveEntryKind.LINK -> MergeEntryKind.LINK
    }

private fun String.isAscii(): Boolean = all { it.code < 0x80 }
