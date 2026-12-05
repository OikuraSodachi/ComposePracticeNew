package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.valueOr

/** ZIP 항목 경로의 길이 한도(UTF-8 바이트). 항목 헤더의 이름 길이 칸이 2바이트다. */
internal const val ZIP_ENTRY_PATH_LIMIT_BYTES = 0xFFFF

/**
 * 고른 항목을 한 폴더 아래의 새 자리로 옮기는 고치기(이름 변경·이동)의 대상.
 * @param selected 옮길 항목 번호
 * @param newSegments 옮길 항목별 옮긴 뒤 세그먼트
 * @param newPaths 옮길 항목별 옮긴 뒤 이름(압축 파일에 적을 이름)
 * @param depth 옮긴 뒤 맨 위 자리의 세그먼트 자리 — 옮겨 갈 폴더의 세그먼트 수
 * @param addedText 옮긴 뒤 이름에 새로 들어가는 글자(새 이름, 옮겨 갈 폴더의 이름들)
 */
internal class ZipRelocation(
    val selected: Set<Int>,
    val newSegments: Map<Int, List<String>>,
    val newPaths: Map<Int, String>,
    val depth: Int,
    val addedText: String,
)

/** 옮긴 뒤의 자리에 기존 항목이 있을 때 어떻게 할지 정한다. 자리는 루트부터의 세그먼트다. */
internal interface ZipOverlapResolver {

    /**
     * 옮길 파일의 자리에 기존 파일이 있다.
     * @param place 겹친 자리
     * @return 기존 파일을 지우고 옮기면 true, 옮기지 않고 원래 자리에 두면 false
     */
    fun replacesFile(place: List<String>): Boolean

    /**
     * 옮길 항목과 기존 항목의 종류(파일·폴더)가 엇갈린다.
     * @param place 겹친 자리
     * @return 옮기지 않고 원래 자리에 두면(폴더면 안쪽 전체) true, 압축 파일을 바꾸지 않고 실패하면 false
     */
    fun skipsKindMismatch(place: List<String>): Boolean
}

/**
 * [relocation]의 옮긴 뒤 이름이 압축 파일에 적을 수 있는 이름인지 판정한다.
 * zip4j는 이름을 바꿀 때 헤더의 UTF-8 표시를 그대로 두므로, UTF-8 표시가 없는 항목의 이름에 ASCII 밖의 글자를 넣으면 실패한다 —
 * 표시대로 이름을 읽는 다른 도구에서 이름이 깨지지 않도록.
 * @param relocation 옮길 항목
 * @param entries 압축 파일에 담긴 순서의 항목
 * @param archiveName 실패 원인에 담을 압축 파일 이름
 * @return 적을 수 없으면 그 실패, 적을 수 있으면 null
 */
internal fun zipRelocationFailureOf(relocation: ZipRelocation, entries: List<ZipRenameEntry>, archiveName: String): IoResult.Failure? {
    relocation.newPaths.values.firstOrNull { it.toByteArray(Charsets.UTF_8).size > ZIP_ENTRY_PATH_LIMIT_BYTES }?.let {
        return IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong(it, ZIP_ENTRY_PATH_LIMIT_BYTES))
    }
    if (!relocation.addedText.isAscii() && relocation.selected.any { !entries[it].isUtf8Name }) {
        return IoResult.ItemFailed(FailureReason.ArchiveEntryNameEncodingUnsupported(archiveName))
    }
    return null
}

/**
 * [relocation]대로 항목을 옮기는 zip4j 고치기를 정한다.
 * 옮긴 뒤의 맨 위 자리 아래에 기존 항목이 있으면 자리마다 합치기 규칙([mergeActionOf])을 얕은 자리부터 적용한다 — 로컬 합치기와 같은 규칙이다.
 * 파일 위의 파일과 종류가 엇갈린 자리는 [resolver]가 정하고, 옮기지 않기로 한 항목(폴더면 안쪽 전체)은 원래 자리에 둔다.
 * 같은 자리로 합칠 때 양쪽에 폴더 항목이 있으면 옮기는 쪽 폴더 항목을 지운다 — 이름이 같은 폴더 항목이 둘 남지 않도록.
 * 옮기지 않는 항목 위의 폴더 항목도 원래 자리에 둔다 — zip4j는 '/'로 끝나는 이름을 바꾸거나 지우면 그 아래 항목도 함께 바꾸거나 지운다.
 * zip4j는 항목을 이름으로만 고르므로, 계획대로 실행한 결과를 실행 전에 그 규칙으로 구해 보고([isolatedResultOf]),
 * 의도와 다른 항목이 바뀌거나 지워지면 아무것도 바꾸지 않고 [FailureReason.ArchiveEntriesNotIsolable]로 실패한다.
 * @param relocation 옮길 항목
 * @param segments 항목별 세그먼트
 * @param infos 항목별 목록 정보
 * @param archiveName 실패 원인에 담을 압축 파일 이름
 * @param resolver 겹친 자리를 어떻게 할지 정하는 ZipOverlapResolver
 * @return 고치기 계획, 또는 압축 파일을 바꾸지 않는 실패(실패 자리는 맨 위 자리부터의 경로)
 */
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

/**
 * [relocation]대로 옮긴 뒤의 맨 위 자리(옮겨 갈 폴더 바로 아래 자리 — [ZipRelocation.depth]) 자신이나 그 안쪽에 이미 있는, 고르지 않은 항목을 찾는다. 이 항목들이 같은 이름의 항목이며 [zipRelocationPlanOf]가 겹침을 처리하는 대상이다.
 * @param relocation 옮길 항목
 * @param segments 항목별 세그먼트
 * @return 기존 항목 번호(압축 파일에 담긴 순서)
 */
internal fun existingUnderTopsOf(relocation: ZipRelocation, segments: List<List<String>?>): List<Int> {
    val tops = relocation.selected.mapTo(HashSet()) { relocation.newSegments.getValue(it).subList(0, relocation.depth + 1) }
    return segments.indices.filter { it !in relocation.selected && segments[it]?.let { s -> s.size > relocation.depth && s.subList(0, relocation.depth + 1) in tops } == true }
}

/**
 * 옮긴 뒤의 자리에서 기존 항목과 겹친 자리를 어떻게 할지 정한 것.
 * @param replacedFiles 덮어써서 지울 기존 파일 항목 번호
 * @param skippedPlaces 옮기지 않기로 한 자리(그 아래 자리 전체도 옮기지 않는다)
 */
private class ResolvedOverlaps(val replacedFiles: Set<Int>, val skippedPlaces: List<List<String>>)

/**
 * 옮긴 뒤의 자리마다 합치기 규칙을 얕은 자리부터 적용한다. 자리는 항목의 경로와 그 위 폴더(폴더 항목이 없어도 경로로 생긴다)이고,
 * 같은 맨 위 자리에 기존 항목이 없으면 겹치는 것이 없다. 옮기지 않기로 한 자리 아래의 자리는 다시 정하지 않는다.
 * @param relocation 옮길 항목
 * @param existing 옮긴 뒤의 맨 위 자리 아래에 이미 있는 항목 번호
 * @param segments 항목별 세그먼트
 * @param infos 항목별 목록 정보
 * @param resolver 겹친 자리를 어떻게 할지 정하는 ZipOverlapResolver
 * @return 정한 것, 또는 규칙이 막은 실패(실패 자리는 맨 위 자리부터의 경로)
 */
private fun resolvedOverlapsOf(
    relocation: ZipRelocation,
    existing: List<Int>,
    segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
    resolver: ZipOverlapResolver,
): IoResult<ResolvedOverlaps> {
    if (existing.isEmpty()) return IoResult.Success(ResolvedOverlaps(emptySet(), emptyList()))
    val depth = relocation.depth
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
                if (resolver.replacesFile(place)) existing.filterTo(replacedFiles) { segments[it] == place } else skippedPlaces += place
            is MergeAction.KindMismatch ->
                if (resolver.skipsKindMismatch(place)) skippedPlaces += place else return failureAt(action, place, depth)
            is MergeAction.LinkInvolved -> return failureAt(action, place, depth)
        }
    }
    return IoResult.Success(ResolvedOverlaps(replacedFiles, skippedPlaces))
}

/** 규칙이 막은 [place]의 실패를 맨 위 자리([depth])부터의 경로로 만든다. */
private fun failureAt(action: MergeAction.Blocked, place: List<String>, depth: Int): IoResult.Failure =
    IoResult.ItemFailed(action.reasonAt(place.drop(depth).joinToString("/")))

/**
 * 실제로 옮길 항목을 정한다. 옮기지 않기로 한 자리 아래의 항목과, 원래 자리에 남는 항목 위의 폴더 항목(zip4j 이름 기준)을 뺀다.
 * @param selected 옮길 항목 번호
 * @param skippedPlaces 옮기지 않기로 한 자리
 * @param newSegments 옮길 항목별 옮긴 뒤 세그먼트
 * @param infos 항목별 목록 정보
 * @return 옮길 항목 번호
 */
private fun movingOf(selected: Set<Int>, skippedPlaces: List<List<String>>, newSegments: Map<Int, List<String>>, infos: List<ArchiveEntryInfo>): Set<Int> {
    if (skippedPlaces.isEmpty()) return selected
    val staying = selected.filter { i -> skippedPlaces.any { newSegments.getValue(i).startsWith(it) } }
    return selected.filterTo(HashSet()) { i ->
        i !in staying && !(infos[i].isFolder && staying.any { isRawAncestor(infos[i].path, infos[it].path) })
    }
}

/**
 * 항목들이 차지하는 자리마다 그 종류를 모은다. 항목의 경로는 그 항목의 종류, 그 위 폴더 자리([depth]보다 깊은 것만)는 폴더다. 한 자리에 항목과 경로로 생긴 폴더가 함께 있으면 항목의 종류를 쓴다.
 * @param items 항목의 세그먼트와 종류
 * @param depth 맨 위 자리의 세그먼트 자리. 이보다 얕은 자리는 모으지 않는다
 * @return 자리별 종류
 */
private fun kindsAt(items: List<Pair<List<String>, MergeEntryKind>>, depth: Int): Map<List<String>, MergeEntryKind> {
    val kinds = HashMap<List<String>, MergeEntryKind>()
    items.forEach { (place, _) -> properPrefixesOf(place).filter { it.size > depth }.forEach { kinds[it] = MergeEntryKind.FOLDER } }
    items.forEach { (place, kind) -> kinds[place] = kind }
    return kinds
}

/**
 * 계획을 zip4j 고치기 순서로 만든다. 덮어쓸 기존 파일을 먼저 지우고, 옮길 항목의 이름을 한 번에 바꾼다.
 * 합치며 지울 폴더 항목과, 이름이 그 앞부분인 옮길 항목(위의 폴더 항목, `x/sub/` 앞의 `x/s` 같은 파일)은 한 번에 바꾸는 데서 빼고, 깊은 자리부터 단계마다 처리한다 —
 * zip4j는 '/'로 끝나는 이름을 지우면 그 아래 항목까지 지우고 이름을 바꾸면 그 이름으로 시작하는 항목도 함께 바꾸므로, 아래 항목을 먼저 옮겨 비운 뒤에 다룬다.
 * @param moving 옮길 항목 번호
 * @param newPaths 옮길 항목별 새 이름
 * @param replacedFiles 덮어써서 지울 기존 파일 항목 번호
 * @param mergedFolders 같은 자리에 기존 폴더 항목이 있어, 합치며 지울 옮기는 쪽 폴더 항목 번호
 * @param segments 항목별 세그먼트
 * @param infos 항목별 목록 정보
 * @return 실행할 순서의 고치기. 빈 고치기는 넣지 않는다
 */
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

/**
 * 원래 이름을 '/'로 나눈 [tokens]에서, 정규화한 세그먼트([extractionSegmentsOf]와 같은 규칙)로 남는 토큰의 번호를 구한다.
 * @param tokens 원래 이름을 '/'로 나눈 것. [extractionSegmentsOf]가 null을 내지 않는 이름이어야 한다
 * @return 세그먼트 순서의 토큰 번호
 */
internal fun segmentTokenIndicesOf(tokens: List<String>): List<Int> {
    val kept = ArrayList<Int>()
    tokens.forEachIndexed { index, token ->
        when (token) {
            "", "." -> Unit
            ".." -> kept.removeAt(kept.lastIndex)
            else -> kept += index
        }
    }
    return kept
}

/** [ancestor]가 [descendant]와 다르고 zip4j 이름 기준으로 그 앞부분이면 true. */
private fun isRawAncestor(ancestor: String, descendant: String): Boolean = ancestor != descendant && descendant.startsWith(ancestor)

/** [names]가 비어 있지 않으면 지우기를 더한다. */
private fun MutableList<ZipEditStep>.addRemove(names: List<String>) {
    if (names.isNotEmpty()) add(ZipEditStep.Remove(names.distinct()))
}

/** [names]가 비어 있지 않으면 이름 바꾸기를 더한다. */
private fun MutableList<ZipEditStep>.addRename(names: Map<String, String>) {
    if (names.isNotEmpty()) add(ZipEditStep.Rename(names))
}

/** [segments]의 진짜 앞부분들(길이 1부터 마지막 하나를 뺀 길이까지). */
private fun properPrefixesOf(segments: List<String>): List<List<String>> = (1 until segments.size).map { segments.subList(0, it) }

/** 이 세그먼트가 [prefix]로 시작하면 true(같으면 true). */
internal fun List<String>.startsWith(prefix: List<String>): Boolean = size >= prefix.size && subList(0, prefix.size) == prefix

/** 이 항목의 합치기 규칙([mergeActionOf])상의 종류. */
private val ArchiveEntryInfo.mergeKind: MergeEntryKind
    get() = when (kind) {
        ArchiveEntryKind.FOLDER -> MergeEntryKind.FOLDER
        ArchiveEntryKind.FILE -> MergeEntryKind.FILE
        ArchiveEntryKind.LINK -> MergeEntryKind.LINK
    }

/** 모든 글자가 ASCII면 true. */
private fun String.isAscii(): Boolean = all { it.code < 0x80 }
