package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.valueOr

/** ZIP 항목 경로의 길이 한도(UTF-8 바이트). 항목 헤더의 이름 길이 칸이 2바이트다. */
internal const val ZIP_ENTRY_PATH_LIMIT_BYTES = 0xFFFF

/**
 * 이름 변경 계획에 쓰는 ZIP 항목 하나.
 * @param info 목록 정보(원래 이름 그대로의 경로와 종류). 종류가 폴더이면 zip4j도 폴더로 다룬다
 * @param isUtf8Name 항목 헤더가 이름을 UTF-8로 표시하는지(general purpose bit 11)
 */
internal data class ZipRenameEntry(val info: ArchiveEntryInfo, val isUtf8Name: Boolean)

/** 사본에 차례로 실행할 zip4j의 이름 기준 고치기 하나. */
internal sealed interface ZipEditStep {

    /**
     * zip4j `removeFiles`. 이름이 정확히 같은 항목을 모두 지우고, '/'로 끝나는 이름은 그 이름으로 시작하는 항목도 모두 지운다. 지금 있는 항목의 이름이 아닌 키는 쓰지 않는다.
     * @param names 지울 항목의 지금 이름
     */
    data class Remove(val names: List<String>) : ZipEditStep

    /**
     * zip4j `renameFiles`. 키로 시작하는 항목마다 키 자리를 값으로 바꾼다(어느 키를 고를지는 정해지지 않는다). 키가 폴더 항목인데 값이 '/'로 끝나지 않으면 값에 '/'를 붙인다. 지금 있는 항목의 이름이 아닌 키는 쓰지 않는다.
     * @param names 지금 이름 → 새 이름
     */
    data class Rename(val names: Map<String, String>) : ZipEditStep
}

/**
 * 사본에 차례로 실행할 zip4j 고치기들.
 * @param steps 실행할 순서의 고치기
 */
internal class ZipRenamePlan(val steps: List<ZipEditStep>) {
    /** 바꿀 것이 없으면(새 이름이 지금 이름과 같다) true. */
    val isEmpty: Boolean get() = steps.isEmpty()
}

/**
 * 내용 보기의 [folderNames] 폴더에서 [key]로 고른 항목의 이름을 [newName]으로 바꾸는 zip4j 고치기를 정한다.
 * 고른 항목은 내용 보기와 같은 판정([selectedEntryPathsOf])으로 찾고, 각 항목의 원래 이름에서 그 폴더 바로 아래 자리의 이름만 바꾼다.
 * 같은 폴더로 합칠 때 양쪽에 같은 자리의 폴더 항목이 있으면 고른 쪽 폴더 항목을 지운다 — 이름이 같은 폴더 항목이 둘 남지 않도록.
 * zip4j는 항목을 이름으로만 고른다(지우기는 이름이 같은 항목 전부, 이름 바꾸기는 그 이름으로 시작하는 항목 전부). 그래서 계획대로 실행한 결과를
 * 실행 전에 그 규칙으로 구해 보고([isolatedResultOf]), 의도와 다른 항목이 바뀌거나 지워지면 아무것도 바꾸지 않고 [FailureReason.ArchiveEntriesNotIsolable]로 실패한다.
 * zip4j는 이름을 바꿀 때 헤더의 UTF-8 표시를 그대로 두므로, UTF-8 표시가 없는 항목의 이름에 ASCII 밖의 글자를 넣으면 실패한다 —
 * 표시대로 이름을 읽는 다른 도구에서 이름이 깨지지 않도록.
 * @param entries 압축 파일에 담긴 순서의 항목
 * @param folderNames 고른 항목이 있는 폴더의 이름들(루트부터)
 * @param key 고른 항목의 키. 압축 해제 위치 밖을 가리키는 경로 항목이 아니어야 한다
 * @param newName 새 이름
 * @param overwrite 같은 이름의 항목이 있을 때 덮어쓰거나 합치는지
 * @param archiveName 실패 원인에 담을 압축 파일 이름
 * @return 고치기 계획, 또는 압축 파일을 바꾸지 않는 실패
 */
internal fun zipRenamePlanOf(
    entries: List<ZipRenameEntry>,
    folderNames: List<String>,
    key: ArchiveEntryKey,
    newName: String,
    overwrite: Boolean,
    archiveName: String,
): IoResult<ZipRenamePlan> {
    val depth = folderNames.size
    val infos = entries.map { it.info }
    val segments = infos.map { extractionSegmentsOf(it.path) }
    val selected = selectedEntryPathsOf(infos, folderNames, setOf(key)).keys
    // 키는 같은 목록(식별값을 확인했다)에서 읽었고 풀 수 없는 경로 항목은 메뉴에 없다 — 여기 닿았다면 구현 오류다
    require(selected.isNotEmpty()) { "목록에 없는 키로 이름을 바꿀 수 없다" }
    require(selected.all { segments[it] != null }) { "압축 해제 위치 밖을 가리키는 항목은 이름을 바꿀 수 없다" }
    if (selected.all { segments[it]!![depth] == newName }) return IoResult.Success(ZipRenamePlan(emptyList()))

    val newPaths = selected.associateWith { renamedPathOf(infos[it].path, depth, newName) }
    newPaths.values.firstOrNull { it.toByteArray(Charsets.UTF_8).size > ZIP_ENTRY_PATH_LIMIT_BYTES }?.let {
        return IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong(it, ZIP_ENTRY_PATH_LIMIT_BYTES))
    }
    if (!newName.isAscii() && selected.any { !entries[it].isUtf8Name }) {
        return IoResult.ItemFailed(FailureReason.ArchiveEntryNameEncodingUnsupported(archiveName))
    }
    val newSegments = selected.associateWith { segments[it]!!.toMutableList().also { s -> s[depth] = newName }.toList() }
    val newPrefix = folderNames + newName
    val existing = entries.indices.filter { it !in selected && segments[it]?.let { s -> s.size > depth && s.subList(0, depth + 1) == newPrefix } == true }
    if (existing.isNotEmpty() && !overwrite) return IoResult.ItemFailed(FailureReason.NameTaken(newName))

    val overlaps = overlapsOf(selected, newSegments, existing, depth, segments, infos).valueOr { return it }
    val steps = editStepsOf(selected, newPaths, overlaps, segments, infos)
    val expected = infos.indices.map { i ->
        when (i) {
            in overlaps.replacedFiles, in overlaps.mergedFolders -> null
            in selected -> newPaths.getValue(i)
            else -> infos[i].path
        }
    }
    if (isolatedResultOf(steps, infos) != expected) return IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(archiveName))
    return IoResult.Success(ZipRenamePlan(steps))
}

/**
 * 이름을 바꾼 뒤의 자리에서 겹치는 항목.
 * @param replacedFiles 덮어써서 지울 기존 파일 항목 번호
 * @param mergedFolders 같은 자리에 기존 폴더 항목이 있어, 합치며 지울 고른 쪽 폴더 항목 번호
 */
private class Overlaps(val replacedFiles: Set<Int>, val mergedFolders: Set<Int>)

/**
 * 이름을 바꾼 뒤의 자리에서 기존 항목과 겹치는 것을 가린다. 자리마다 합치기 규칙([mergeActionOf])을 얕은 자리부터 적용한다 — 로컬 합치기와 같은 규칙이다.
 * 자리는 항목의 경로와 그 위 폴더(폴더 항목이 없어도 경로로 생긴다)이고, 같은 이름의 기존 항목이 없으면 겹치는 것이 없다.
 * 교체하는 자리의 기존 파일은 지우고, 합치는 자리에 양쪽 모두 폴더 항목이 있으면 고른 쪽 폴더 항목을 지운다.
 * @param selected 이름을 바꿀 항목 번호
 * @param newSegments 이름을 바꿀 항목의 바꾼 뒤 세그먼트
 * @param existing 새 이름 아래에 이미 있는 항목 번호
 * @param depth 새 이름의 세그먼트 자리
 * @param segments 항목별 세그먼트
 * @param infos 항목별 목록 정보
 * @return 겹치는 항목, 또는 규칙이 막은 실패(실패 자리는 새 이름부터의 경로)
 */
private fun overlapsOf(
    selected: Set<Int>,
    newSegments: Map<Int, List<String>>,
    existing: List<Int>,
    depth: Int,
    segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
): IoResult<Overlaps> {
    if (existing.isEmpty()) return IoResult.Success(Overlaps(emptySet(), emptySet()))
    val movingAt = kindsAt(selected.map { newSegments.getValue(it) to infos[it].mergeKind }, depth)
    val existingAt = kindsAt(existing.map { segments[it]!! to infos[it].mergeKind }, depth)
    val replacedFiles = HashSet<Int>()
    val mergedFolders = HashSet<Int>()
    for ((place, moving) in movingAt.entries.sortedBy { it.key.size }) {
        when (val action = mergeActionOf(moving, existingAt[place])) {
            MergeAction.Move -> Unit
            MergeAction.Replace -> existing.filterTo(replacedFiles) { segments[it] == place }
            MergeAction.MergeInto -> if (existing.any { segments[it] == place && infos[it].isFolder }) {
                selected.filterTo(mergedFolders) { newSegments.getValue(it) == place && infos[it].isFolder }
            }
            is MergeAction.Blocked -> return IoResult.ItemFailed(action.reasonAt(place.drop(depth).joinToString("/")))
        }
    }
    return IoResult.Success(Overlaps(replacedFiles, mergedFolders))
}

/**
 * 항목들이 차지하는 자리마다 그 종류를 모은다. 항목의 경로는 그 항목의 종류, 그 위 폴더 자리([depth]보다 깊은 것만)는 폴더다. 한 자리에 항목과 경로로 생긴 폴더가 함께 있으면 항목의 종류를 쓴다.
 * @param items 항목의 세그먼트와 종류
 * @param depth 새 이름의 세그먼트 자리. 이보다 얕은 자리는 모으지 않는다
 * @return 자리별 종류
 */
private fun kindsAt(items: List<Pair<List<String>, MergeEntryKind>>, depth: Int): Map<List<String>, MergeEntryKind> {
    val kinds = HashMap<List<String>, MergeEntryKind>()
    items.forEach { (place, _) -> properPrefixesOf(place).filter { it.size > depth }.forEach { kinds[it] = MergeEntryKind.FOLDER } }
    items.forEach { (place, kind) -> kinds[place] = kind }
    return kinds
}

/**
 * 계획을 zip4j 고치기 순서로 만든다. 덮어쓸 기존 파일을 먼저 지우고, 고른 항목의 이름을 한 번에 바꾼다.
 * 합치며 지울 폴더 항목과, 이름이 그 앞부분인 고른 항목(위의 폴더 항목, `x/sub/` 앞의 `x/s` 같은 파일)은 한 번에 바꾸는 데서 빼고, 깊은 자리부터 단계마다 처리한다 —
 * zip4j는 '/'로 끝나는 이름을 지우면 그 아래 항목까지 지우고 이름을 바꾸면 그 이름으로 시작하는 항목도 함께 바꾸므로, 아래 항목을 먼저 옮겨 비운 뒤에 다룬다.
 * @param selected 이름을 바꿀 항목 번호
 * @param newPaths 이름을 바꿀 항목별 새 이름
 * @param overlaps 겹치는 항목
 * @param segments 항목별 세그먼트
 * @param infos 항목별 목록 정보
 * @return 실행할 순서의 고치기. 빈 고치기는 넣지 않는다
 */
private fun editStepsOf(
    selected: Set<Int>,
    newPaths: Map<Int, String>,
    overlaps: Overlaps,
    segments: List<List<String>?>,
    infos: List<ArchiveEntryInfo>,
): List<ZipEditStep> {
    val merged = overlaps.mergedFolders
    val deferred = selected.filter { a -> a !in merged && merged.any { m -> isRawAncestor(infos[a].path, infos[m].path) } }.toSet()
    val leveled = merged + deferred
    val steps = ArrayList<ZipEditStep>()
    steps.addRemove(overlaps.replacedFiles.map { infos[it].path })
    steps.addRename((selected - leveled).associate { infos[it].path to newPaths.getValue(it) })
    leveled.groupBy { segments[it]!!.size }.toSortedMap(reverseOrder()).values.forEach { level ->
        steps.addRemove(level.filter { it in merged }.map { infos[it].path })
        steps.addRename(level.filter { it in deferred }.associate { infos[it].path to newPaths.getValue(it) })
    }
    return steps
}

/**
 * zip4j 규칙으로 [steps]를 [infos]에 차례로 실행한 결과를 구한다.
 * @param steps 실행할 고치기
 * @param infos 항목별 목록 정보
 * @return 항목 번호별 결과 이름(지워졌으면 null). 이름 바꾸기에서 한 항목이 결과가 다른 둘 이상의 키로 시작하면(zip4j가 어느 쪽을 고를지 정해지지 않는다) null
 */
internal fun isolatedResultOf(steps: List<ZipEditStep>, infos: List<ArchiveEntryInfo>): List<String?>? {
    val names = infos.mapTo(ArrayList<String?>()) { it.path }
    for (step in steps) {
        when (step) {
            is ZipEditStep.Remove -> {
                val keys = step.names.filter { zip4jHeaderOf(it, names) != null }
                names.indices.forEach { i ->
                    val name = names[i] ?: return@forEach
                    if (keys.any { name == it || (it.endsWith('/') && name.startsWith(it)) }) names[i] = null
                }
            }
            is ZipEditStep.Rename -> {
                val keys = step.names.mapNotNull { (from, to) ->
                    val header = zip4jHeaderOf(from, names) ?: return@mapNotNull null
                    from to if (infos[header].isFolder && !to.endsWith('/')) "$to/" else to
                }
                val renamed = names.map { name ->
                    name ?: return@map null
                    val results = keys.filter { (from, _) -> name.startsWith(from) }.mapTo(HashSet()) { (from, to) -> to + name.substring(from.length) }
                    if (results.size > 1) return null
                    results.singleOrNull() ?: name
                }
                names.clear()
                names += renamed
            }
        }
    }
    return names
}

/**
 * zip4j가 고치기의 키 [key]를 지금 있는 항목으로 받아들일 때 찾는 항목 번호를 구한다 — 이름이 같은 항목, 없으면 '\\'를 '/'로, 그래도 없으면 '/'를 '\\'로 바꾼 이름과 같은 항목.
 * @param key 고치기의 키
 * @param names 항목 번호별 지금 이름(지워졌으면 null)
 * @return 찾은 항목 번호. 없으면 null(zip4j는 그 키를 쓰지 않는다)
 */
private fun zip4jHeaderOf(key: String, names: List<String?>): Int? =
    sequenceOf(key, key.replace('\\', '/'), key.replace('/', '\\')).firstNotNullOfOrNull { candidate -> names.indexOf(candidate).takeIf { it >= 0 } }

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

/**
 * 원래 이름 [raw]에서 정규화한 세그먼트의 [depth]번째 자리의 이름을 [newName]으로 바꾼다. 나머지 글자(빈 자리, `.`, `..`, 끝의 '/')는 그대로 둔다.
 * 세그먼트는 [extractionSegmentsOf]와 같은 규칙으로 센다.
 * @param raw 원래 이름. [extractionSegmentsOf]가 [depth]보다 많은 세그먼트를 내는 이름이어야 한다
 * @param depth 바꿀 세그먼트 자리
 * @param newName 새 이름
 * @return 바꾼 이름
 */
private fun renamedPathOf(raw: String, depth: Int, newName: String): String {
    val tokens = raw.split('/').toMutableList()
    val kept = ArrayList<Int>()
    tokens.forEachIndexed { index, token ->
        when (token) {
            "", "." -> Unit
            ".." -> kept.removeAt(kept.lastIndex)
            else -> kept += index
        }
    }
    tokens[kept[depth]] = newName
    return tokens.joinToString("/")
}

/** [segments]의 진짜 앞부분들(길이 1부터 마지막 하나를 뺀 길이까지). */
private fun properPrefixesOf(segments: List<String>): List<List<String>> = (1 until segments.size).map { segments.subList(0, it) }

/** 폴더 항목이면 true. */
private val ArchiveEntryInfo.isFolder: Boolean get() = kind == ArchiveEntryKind.FOLDER

/** 이 항목의 합치기 규칙([mergeActionOf])상의 종류. */
private val ArchiveEntryInfo.mergeKind: MergeEntryKind
    get() = when (kind) {
        ArchiveEntryKind.FOLDER -> MergeEntryKind.FOLDER
        ArchiveEntryKind.FILE -> MergeEntryKind.FILE
        ArchiveEntryKind.LINK -> MergeEntryKind.LINK
    }

/** 모든 글자가 ASCII면 true. */
private fun String.isAscii(): Boolean = all { it.code < 0x80 }
