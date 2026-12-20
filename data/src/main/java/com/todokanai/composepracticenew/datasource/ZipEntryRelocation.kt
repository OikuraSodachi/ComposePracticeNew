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
    resolver: ZipOverlapResolver,
): IoResult<ZipEditPlan> {
    val selected = relocation.selected
    val existing = existingUnderTopsOf(relocation, segments)
    val resolved = resolvedOverlapsOf(relocation, existing, segments, infos, resolver).valueOr { return it }
    val moving = movingOf(selected, resolved.staying, segments, infos)
    val remainingFolders = (existing + (selected - moving)).filter { infos[it].isFolder }.mapTo(HashSet()) { segments[it]!! }
    val mergedFolders = moving.filterTo(HashSet()) { infos[it].isFolder && relocation.newSegments.getValue(it) in remainingFolders }
    val edits = infos.indices.map { i ->
        when (i) {
            in resolved.replacedFiles, in mergedFolders -> ZipEntryEdit.Remove
            in moving -> ZipEntryEdit.Rename(relocation.newPaths.getValue(i))
            else -> ZipEntryEdit.Keep
        }
    }
    return IoResult.Success(ZipEditPlan(edits))
}

internal fun existingUnderTopsOf(relocation: ZipRelocation, segments: List<List<String>?>): List<Int> =
    underTopsOf(relocation, segments.indices.filter { it !in relocation.selected }, segments)

private fun underTopsOf(relocation: ZipRelocation, items: List<Int>, segments: List<List<String>?>): List<Int> {
    val topSize = relocation.targetFolderDepth + 1
    val tops = relocation.selected.mapTo(HashSet()) { relocation.newSegments.getValue(it).subList(0, topSize) }
    return items.filter { segments[it]?.let { s -> s.size >= topSize && s.subList(0, topSize) in tops } == true }
}

private class ResolvedOverlaps(val replacedFiles: Set<Int>, val staying: List<Int>)

private fun resolvedOverlapsOf(
    relocation: ZipRelocation,
    existing: List<Int>,
    segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
    resolver: ZipOverlapResolver,
): IoResult<ResolvedOverlaps> {
    if (existing.isEmpty()) return IoResult.Success(ResolvedOverlaps(emptySet(), emptyList()))
    val depth = relocation.targetFolderDepth
    val movingAt = kindsAt(relocation.selected.map { relocation.newSegments.getValue(it) to infos[it].mergeKind }, depth)
    val places = movingAt.entries.sortedBy { it.key.size }
    val replacedPlaces = HashSet<List<String>>()
    val skippedPlaces = ArrayList<List<String>>()
    while (true) {
        val staying = stayingOf(relocation, skippedPlaces)
        val remaining = existing + underTopsOf(relocation, staying, segments)
        val remainingTops = remaining.mapTo(HashSet()) { segments[it]!!.subList(0, depth + 1) }
        val remainingAt = kindsAt(remaining.map { segments[it]!! to infos[it].mergeKind }, depth)
        val skippedBefore = skippedPlaces.size
        for ((place, moving) in places) {
            if (place.subList(0, depth + 1) !in remainingTops || place.isUnderAny(skippedPlaces)) continue
            when (val action = mergeActionOf(moving, remainingAt[place])) {
                MergeAction.Move, MergeAction.MergeInto -> Unit
                MergeAction.Replace ->
                    if (place !in replacedPlaces) {
                        if (resolver.fileOverlapChoice(place) == ConflictChoice.PROCEED) replacedPlaces += place else skippedPlaces += place
                    }
                is MergeAction.KindMismatch ->
                    if (resolver.kindMismatchChoice(place) == KindMismatchChoice.SKIP) skippedPlaces += place else return failureAt(action, place, depth)
                is MergeAction.LinkInvolved -> return failureAt(action, place, depth)
            }
        }
        if (skippedPlaces.size == skippedBefore) {
            val replacedFiles = remaining.filterTo(HashSet()) { segments[it]!!.let { s -> s in replacedPlaces && !s.isUnderAny(skippedPlaces) } }
            return IoResult.Success(ResolvedOverlaps(replacedFiles, staying))
        }
    }
}

private fun stayingOf(relocation: ZipRelocation, skippedPlaces: List<List<String>>): List<Int> =
    relocation.selected.filter { relocation.newSegments.getValue(it).isUnderAny(skippedPlaces) }

private fun List<String>.isUnderAny(places: List<List<String>>): Boolean = places.any { startsWith(it) }

private fun failureAt(action: MergeAction.Blocked, place: List<String>, depth: Int): IoResult.Failure =
    IoResult.ItemFailed(action.reasonAt(place.drop(depth).joinToString("/")))

private fun movingOf(selected: Set<Int>, staying: List<Int>, segments: List<List<String>?>, infos: List<ArchiveEntryInfo>): Set<Int> {
    if (staying.isEmpty()) return selected
    val stayingIndices = staying.toHashSet()
    return selected.filterTo(HashSet()) { i ->
        i !in stayingIndices && !(infos[i].isFolder && staying.any { segments[it]!!.startsWith(segments[i]!!) })
    }
}

private fun kindsAt(items: List<Pair<List<String>, MergeEntryKind>>, depth: Int): Map<List<String>, MergeEntryKind> {
    val kinds = HashMap<List<String>, MergeEntryKind>()
    items.forEach { (place, _) -> properPrefixesOf(place).filter { it.size > depth }.forEach { kinds[it] = MergeEntryKind.FOLDER } }
    items.forEach { (place, kind) -> kinds[place] = kind }
    return kinds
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
