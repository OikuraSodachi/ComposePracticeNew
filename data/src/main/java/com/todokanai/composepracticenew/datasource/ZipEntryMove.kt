package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind

/** 겹친 자리는 압축 파일에 추가([appendPlanOf])와 같이 묻는다. */
internal fun zipMovePlanOf(
    entries: List<ZipRenameEntry>,
    folderNames: List<String>,
    keys: Set<ArchiveEntryKey>,
    destination: List<String>,
    archiveName: String,
    ask: (WriteConflict) -> ConflictChoice,
): IoResult<ZipEditPlan> {
    val depth = folderNames.size
    val infos = entries.map { it.info }
    val segments = infos.map { extractionSegmentsOf(it.path) }
    val selected = selectedEntryPathsOf(infos, folderNames, keys).keys
    // 키는 같은 목록(식별값을 확인했다)에서 읽었고, 풀 수 없는 경로 항목·맞지 않는 목적지는 화면과 UseCase가 막는다 — 여기 닿았다면 구현 오류다
    require(selected.isNotEmpty()) { "목록에 없는 키로 항목을 옮길 수 없다" }
    require(selected.all { segments[it] != null }) { "압축 해제 위치 밖을 가리키는 항목은 옮길 수 없다" }
    require(destination != folderNames) { "고른 항목이 있는 폴더로 옮길 수 없다" }
    require(keys.none { it is ArchiveEntryKey.Folder && destination.startsWith(folderNames + it.name) }) { "고른 폴더 안으로 옮길 수 없다" }

    val relocation = ZipRelocation(
        selected = selected,
        newSegments = selected.associateWith { destination + segments[it]!!.drop(depth) },
        newPaths = selected.associateWith { movedPathOf(infos[it].path, depth, destination) },
        targetFolderDepth = destination.size,
        addedText = destination.joinToString("/"),
    )
    zipRelocationFailureOf(relocation, entries, archiveName)?.let { return it }
    return zipRelocationPlanOf(relocation, segments, infos, archiveName, AskingResolver(archiveName, ask))
}

private class AskingResolver(private val archiveName: String, private val ask: (WriteConflict) -> ConflictChoice) : ZipOverlapResolver {

    override fun fileOverlapChoice(placeFromRoot: List<String>): ConflictChoice =
        ask(zipWriteConflictOf(placeFromRoot.joinToString("/"), archiveName, WriteConflictKind.FILE))

    // 종류가 엇갈리면 건너뛰기만 할 수 있다([WriteConflictKind.canProceed]) — 답은 확인을 받는 것뿐이다
    override fun kindMismatchChoice(placeFromRoot: List<String>): KindMismatchChoice {
        ask(zipWriteConflictOf(placeFromRoot.joinToString("/"), archiveName, WriteConflictKind.TYPE_MISMATCH))
        return KindMismatchChoice.SKIP
    }
}

private fun movedPathOf(raw: String, depth: Int, destination: List<String>): String {
    val tokens = raw.split('/')
    val kept = requireNotNull(segmentTokenIndicesOf(tokens)) { "풀 수 없는 경로는 옮기지 않는다: $raw" }
    require(kept.size > depth) { "옮길 앞부분보다 세그먼트가 많아야 한다: $raw" }
    return destination.joinToString("") { "$it/" } + tokens.subList(kept[depth], tokens.size).joinToString("/")
}
