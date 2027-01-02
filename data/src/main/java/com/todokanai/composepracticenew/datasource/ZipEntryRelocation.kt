package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.valueOr
import net.lingala.zip4j.util.InternalZipConstants

internal const val ZIP_ENTRY_PATH_LIMIT_BYTES = InternalZipConstants.MAX_FILE_NAME_LENGTH

internal fun zipPathTooLongFailureOf(paths: Collection<String>): IoResult.Failure? =
    paths.firstOrNull { it.toByteArray(Charsets.UTF_8).size > ZIP_ENTRY_PATH_LIMIT_BYTES }
        ?.let { IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong(it, ZIP_ENTRY_PATH_LIMIT_BYTES)) }

internal class PlacedZipEntry(val source: ZipRenameEntry, val tokens: List<String>, val segmentTokenIndices: List<Int>) {
    val info: ArchiveEntryInfo get() = source.info
    val segments: List<String> = segmentTokenIndices.map(tokens::get)
}

internal class ZipEntryDestination(val segments: List<String>, val path: String)

internal sealed interface ZipRelocationEntry {

    data object Unplaced : ZipRelocationEntry

    class Staying(val entry: PlacedZipEntry) : ZipRelocationEntry

    class Moving(val entry: PlacedZipEntry, val destination: ZipEntryDestination) : ZipRelocationEntry
}

internal class ZipRelocation(val entries: List<ZipRelocationEntry>, val targetFolderDepth: Int, val addedText: String) {
    val staying: List<PlacedZipEntry> = entries.filterIsInstance<ZipRelocationEntry.Staying>().map { it.entry }
    val moving: List<ZipRelocationEntry.Moving> = entries.filterIsInstance<ZipRelocationEntry.Moving>()
}

internal fun zipRelocationEntriesOf(
    entries: List<ZipRenameEntry>,
    selected: Set<Int>,
    destinationOf: (PlacedZipEntry) -> ZipEntryDestination,
): List<ZipRelocationEntry> = entries.mapIndexed { index, entry ->
    val placed = placedZipEntryOf(entry)
    when {
        placed == null -> ZipRelocationEntry.Unplaced.also { require(index !in selected) { "자리를 정할 수 없는 항목은 옮길 수 없다: ${entry.info.path}" } }
        index in selected -> ZipRelocationEntry.Moving(placed, destinationOf(placed))
        else -> ZipRelocationEntry.Staying(placed)
    }
}

private fun placedZipEntryOf(entry: ZipRenameEntry): PlacedZipEntry? {
    val tokens = entry.info.path.split('/')
    return segmentTokenIndicesOf(tokens)?.let { PlacedZipEntry(entry, tokens, it) }
}

internal interface ZipOverlapResolver {

    suspend fun fileOverlapChoice(placeFromRoot: List<String>): ConflictChoice

    suspend fun kindMismatchChoice(placeFromRoot: List<String>): KindMismatchChoice
}

internal enum class KindMismatchChoice {
    SKIP,

    FAIL
}

internal fun zipRelocationFailureOf(relocation: ZipRelocation, archiveName: String): IoResult.Failure? {
    zipPathTooLongFailureOf(relocation.moving.map { it.destination.path })?.let { return it }
    if (!relocation.addedText.isAscii() && relocation.moving.any { !it.entry.source.isUtf8Name }) {
        return IoResult.ItemFailed(FailureReason.ArchiveEntryNameEncodingUnsupported(archiveName))
    }
    return null
}

internal suspend fun zipRelocationPlanOf(relocation: ZipRelocation, resolver: ZipOverlapResolver): IoResult<ZipEditPlan> {
    val resolved = resolvedOverlapsOf(relocation, resolver).valueOr { return it }
    return IoResult.Success(ZipEditPlan(relocation.entries.map { zipEntryEditOf(it, resolved) }))
}

private fun zipEntryEditOf(entry: ZipRelocationEntry, resolved: ResolvedOverlaps): ZipEntryEdit = when (entry) {
    ZipRelocationEntry.Unplaced -> ZipEntryEdit.Keep
    is ZipRelocationEntry.Staying -> if (entry.entry in resolved.replacedFiles) ZipEntryEdit.Remove else ZipEntryEdit.Keep
    is ZipRelocationEntry.Moving -> when {
        entry.entry in resolved.replacedFiles -> ZipEntryEdit.Remove
        entry.entry in resolved.remaining.skippedWithFoldersAbove -> ZipEntryEdit.Keep
        isMergedFolder(entry, resolved.remaining) -> ZipEntryEdit.Remove
        else -> ZipEntryEdit.Rename(entry.destination.path)
    }
}

private fun isMergedFolder(moving: ZipRelocationEntry.Moving, remaining: RemainingEntries): Boolean =
    moving.entry.info.kind == ArchiveEntryKind.FOLDER && remaining.hasFolderEntryAt(moving.destination.segments)

internal fun existingUnderTopsOf(relocation: ZipRelocation): List<PlacedZipEntry> = underTopsOf(relocation, relocation.staying)

private fun underTopsOf(relocation: ZipRelocation, items: List<PlacedZipEntry>): List<PlacedZipEntry> {
    val topSize = relocation.targetFolderDepth + 1
    val tops = relocation.moving.mapTo(HashSet()) { it.destination.segments.subList(0, topSize) }
    return items.filter { it.segments.size >= topSize && it.segments.subList(0, topSize) in tops }
}

private class ResolvedOverlaps(val remaining: RemainingEntries, val replacedFiles: Set<PlacedZipEntry>)

private suspend fun resolvedOverlapsOf(relocation: ZipRelocation, resolver: ZipOverlapResolver): IoResult<ResolvedOverlaps> {
    val existing = existingUnderTopsOf(relocation)
    val places = movingPlacesOf(relocation)
    val answers = OverlapAnswers(resolver)
    while (true) {
        val remaining = RemainingEntries(relocation, existing, skippedEntriesOf(relocation, answers))
        val skippedBefore = answers.skippedCount
        judgePlaces(places, remaining, answers, relocation.targetFolderDepth)?.let { failure -> return failure }
        if (answers.skippedCount == skippedBefore) return IoResult.Success(ResolvedOverlaps(remaining, remaining.entriesAt(answers::isReplaced)))
    }
}

private class MovingPlace(val place: List<String>, val kind: MergeEntryKind)

private fun movingPlacesOf(relocation: ZipRelocation): List<MovingPlace> =
    kindsAt(relocation.moving.map { it.destination.segments to it.entry.info.mergeKind }, relocation.targetFolderDepth)
        .map { (place, kind) -> MovingPlace(place, kind) }
        .sortedBy { it.place.size }

private suspend fun judgePlaces(places: List<MovingPlace>, remaining: RemainingEntries, answers: OverlapAnswers, depth: Int): IoResult.Failure? =
    places.firstNotNullOfOrNull { moving -> if (answers.isSkipped(moving.place)) null else judgePlace(moving, remaining, answers, depth) }

private suspend fun judgePlace(moving: MovingPlace, remaining: RemainingEntries, answers: OverlapAnswers, depth: Int): IoResult.Failure? {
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

    suspend fun askFileOverlap(place: List<String>) {
        if (place in replacedPlaces) return
        when (resolver.fileOverlapChoice(place)) {
            ConflictChoice.PROCEED -> replacedPlaces += place
            ConflictChoice.SKIP -> skippedPlaces += place
        }
    }

    suspend fun askKindMismatch(place: List<String>): KindMismatchChoice =
        resolver.kindMismatchChoice(place).also { if (it == KindMismatchChoice.SKIP) skippedPlaces += place }
}

private class RemainingEntries(
    relocation: ZipRelocation,
    existing: List<PlacedZipEntry>,
    skipped: List<PlacedZipEntry>,
) {
    private val topSize = relocation.targetFolderDepth + 1
    private val entries = existing + underTopsOf(relocation, skipped)
    private val tops = entries.mapTo(HashSet()) { it.segments.subList(0, topSize) }
    private val kinds = kindsAt(entries.map { it.segments to it.info.mergeKind }, relocation.targetFolderDepth)

    private val skippedEntriesWithFoldersAbove by lazy { withFolderEntriesAbove(skipped, relocation.moving.map { it.entry }) }

    val skippedWithFoldersAbove: Set<PlacedZipEntry> by lazy { skippedEntriesWithFoldersAbove.toHashSet() }

    private val folderEntryPlaces by lazy { (existing + skippedEntriesWithFoldersAbove).filter { it.info.isFolder }.mapTo(HashSet()) { it.segments } }

    fun overlapActionOf(moving: MovingPlace): MergeAction? =
        if (moving.place.subList(0, topSize) in tops) mergeActionInMergedFolderOf(moving.kind, kinds[moving.place]) else null

    fun hasFolderEntryAt(place: List<String>): Boolean = place in folderEntryPlaces

    fun entriesAt(matches: (List<String>) -> Boolean): Set<PlacedZipEntry> = entries.filterTo(HashSet()) { matches(it.segments) }
}

private fun skippedEntriesOf(relocation: ZipRelocation, answers: OverlapAnswers): List<PlacedZipEntry> =
    relocation.moving.filter { answers.isSkipped(it.destination.segments) }.map { it.entry }

private fun withFolderEntriesAbove(skipped: List<PlacedZipEntry>, moving: List<PlacedZipEntry>): List<PlacedZipEntry> {
    if (skipped.isEmpty()) return emptyList()
    return skipped + moving.filter { folder -> folder.info.isFolder && skipped.any { it.segments.startsWith(folder.segments) } }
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
