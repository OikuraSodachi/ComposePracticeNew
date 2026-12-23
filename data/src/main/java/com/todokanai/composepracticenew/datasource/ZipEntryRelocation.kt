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
    val resolved = resolvedOverlapsOf(relocation, segments, infos, resolver).valueOr { return it }
    val moving = relocation.selected - resolved.remaining.skippedWithFoldersAbove
    val mergedFolders = moving.filterTo(HashSet()) { infos[it].kind == ArchiveEntryKind.FOLDER && resolved.remaining.hasFolderEntryAt(relocation.newSegments.getValue(it)) }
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

private class ResolvedOverlaps(val remaining: RemainingEntries, val replacedFiles: Set<Int>)

private fun resolvedOverlapsOf(
    relocation: ZipRelocation,
    segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
    resolver: ZipOverlapResolver,
): IoResult<ResolvedOverlaps> {
    val existing = existingUnderTopsOf(relocation, segments)
    val places = movingPlacesOf(relocation, infos)
    val answers = OverlapAnswers(resolver)
    while (true) {
        val remaining = RemainingEntries(relocation, existing, skippedEntriesOf(relocation, answers), segments, infos)
        val skippedBefore = answers.skippedCount
        judgePlaces(places, remaining, answers, relocation.targetFolderDepth)?.let { failure -> return failure }
        if (answers.skippedCount == skippedBefore) return IoResult.Success(ResolvedOverlaps(remaining, remaining.entriesAt(answers::isReplaced)))
    }
}

private class MovingPlace(val place: List<String>, val kind: MergeEntryKind)

private fun movingPlacesOf(relocation: ZipRelocation, infos: List<ArchiveEntryInfo>): List<MovingPlace> =
    kindsAt(relocation.selected.map { relocation.newSegments.getValue(it) to infos[it].mergeKind }, relocation.targetFolderDepth)
        .map { (place, kind) -> MovingPlace(place, kind) }
        .sortedBy { it.place.size }

private fun judgePlaces(places: List<MovingPlace>, remaining: RemainingEntries, answers: OverlapAnswers, depth: Int): IoResult.Failure? =
    places.firstNotNullOfOrNull { moving -> if (answers.isSkipped(moving.place)) null else judgePlace(moving, remaining, answers, depth) }

private fun judgePlace(moving: MovingPlace, remaining: RemainingEntries, answers: OverlapAnswers, depth: Int): IoResult.Failure? {
    when (val action = remaining.overlapActionOf(moving)) {
        null, MergeAction.MergeInto -> Unit
        MergeAction.Replace -> answers.askFileOverlap(moving.place)
        is MergeAction.KindMismatch ->
            if (answers.askKindMismatch(moving.place) == KindMismatchChoice.FAIL) return failureAt(action, moving.place, depth)
        is MergeAction.LinkInvolved -> return failureAt(action, moving.place, depth)
    }
    return null
}

private class OverlapAnswers(private val resolver: ZipOverlapResolver) {
    private val replacedPlaces = HashSet<List<String>>()
    private val skippedPlaces = ArrayList<List<String>>()

    val skippedCount: Int get() = skippedPlaces.size

    fun isSkipped(place: List<String>): Boolean = place.isUnderAny(skippedPlaces)

    fun isReplaced(place: List<String>): Boolean = place in replacedPlaces && !isSkipped(place)

    fun askFileOverlap(place: List<String>) {
        if (place in replacedPlaces) return
        when (resolver.fileOverlapChoice(place)) {
            ConflictChoice.PROCEED -> replacedPlaces += place
            ConflictChoice.SKIP -> skippedPlaces += place
        }
    }

    fun askKindMismatch(place: List<String>): KindMismatchChoice =
        resolver.kindMismatchChoice(place).also { if (it == KindMismatchChoice.SKIP) skippedPlaces += place }
}

private class RemainingEntries(
    relocation: ZipRelocation,
    existing: List<Int>,
    skipped: List<Int>,
    private val segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
) {
    private val topSize = relocation.targetFolderDepth + 1
    private val entries = existing + underTopsOf(relocation, skipped, segments)
    private val tops = entries.mapTo(HashSet()) { placeOf(it).subList(0, topSize) }
    private val kinds = kindsAt(entries.map { placeOf(it) to infos[it].mergeKind }, relocation.targetFolderDepth)

    val skippedWithFoldersAbove: Set<Int> by lazy { withFolderEntriesAbove(skipped, relocation.selected, segments, infos) }

    private val folderEntryPlaces by lazy { (existing + skippedWithFoldersAbove).filter { infos[it].isFolder }.mapTo(HashSet()) { placeOf(it) } }

    fun overlapActionOf(moving: MovingPlace): MergeAction? =
        if (moving.place.subList(0, topSize) in tops) mergeActionInMergedFolderOf(moving.kind, kinds[moving.place]) else null

    fun hasFolderEntryAt(place: List<String>): Boolean = place in folderEntryPlaces

    fun entriesAt(matches: (List<String>) -> Boolean): Set<Int> = entries.filterTo(HashSet()) { matches(placeOf(it)) }

    private fun placeOf(entry: Int): List<String> = segments[entry]!!
}

private fun skippedEntriesOf(relocation: ZipRelocation, answers: OverlapAnswers): List<Int> =
    relocation.selected.filter { answers.isSkipped(relocation.newSegments.getValue(it)) }

private fun withFolderEntriesAbove(skipped: List<Int>, selected: Set<Int>, segments: List<List<String>?>, infos: List<ArchiveEntryInfo>): Set<Int> {
    if (skipped.isEmpty()) return emptySet()
    return skipped.toSet() + selected.filter { i -> infos[i].isFolder && skipped.any { segments[it]!!.startsWith(segments[i]!!) } }
}

private fun List<String>.isUnderAny(places: List<List<String>>): Boolean = places.any { startsWith(it) }

private fun failureAt(action: MergeAction.Blocked, place: List<String>, depth: Int): IoResult.Failure =
    IoResult.ItemFailed(action.reasonAt(place.drop(depth).joinToString("/")))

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
        ArchiveEntryKind.FOLDER, ArchiveEntryKind.FOLDER_WITH_CONTENT -> MergeEntryKind.FOLDER
        ArchiveEntryKind.FILE -> MergeEntryKind.FILE
        ArchiveEntryKind.LINK -> MergeEntryKind.LINK
    }

private fun String.isAscii(): Boolean = all { it.code < 0x80 }
