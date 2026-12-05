package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind

/**
 * 내용 보기의 [folderNames] 폴더에서 [keys]로 고른 항목을 [destination] 폴더로 옮기는 zip4j 고치기를 정한다.
 * 고른 항목은 내용 보기와 같은 판정([selectedEntryPathsOf])으로 찾고, 각 항목의 원래 이름에서 [folderNames] 폴더까지의 앞부분을 [destination] 폴더로 바꾼다.
 * 이름을 적을 수 있는지와 겹친 자리의 처리는 옮기는 고치기의 공통 규칙([zipRelocationFailureOf]·[zipRelocationPlanOf])을 따른다.
 * 겹친 자리는 압축 파일에 추가([appendPlanOf])와 같이 묻는다: 폴더끼리는 묻지 않고 합치고, 파일끼리는 묻고, 종류가 엇갈리면 건너뛰기만 할 수 있다. 건너뛴 항목은 원래 자리에 남는다.
 * @param entries 압축 파일에 담긴 순서의 항목
 * @param folderNames 고른 항목이 있는 폴더의 이름들(루트부터)
 * @param keys 고른 항목의 키. 비어 있지 않아야 하고, 압축 해제 위치 밖을 가리키는 경로 항목이 없어야 한다
 * @param destination 옮겨 갈 폴더의 이름들(루트부터). [folderNames]와 다르고 고른 폴더의 안쪽이 아니어야 한다
 * @param archiveName 질문과 실패 원인에 담을 압축 파일 이름
 * @param ask 겹침의 처리 방법을 묻는 함수
 * @return 고치기 계획, 또는 압축 파일을 바꾸지 않는 실패. 모두 건너뛰면 빈 계획
 */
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
    require(keys.none { it is ArchiveEntryKey.Folder && isInside(destination, folderNames + it.name) }) { "고른 폴더 안으로 옮길 수 없다" }

    val relocation = ZipRelocation(
        selected = selected,
        newSegments = selected.associateWith { destination + segments[it]!!.drop(depth) },
        newPaths = selected.associateWith { movedPathOf(infos[it].path, depth, destination) },
        depth = destination.size,
        addedText = destination.joinToString("/"),
    )
    zipRelocationFailureOf(relocation, entries, archiveName)?.let { return it }
    return zipRelocationPlanOf(relocation, segments, infos, archiveName, AskingResolver(archiveName, ask))
}

/**
 * 겹친 자리를 사용자에게 묻는 이동의 처리.
 * @param archiveName 질문에 보일 압축 파일 이름
 * @param ask 겹침의 처리 방법을 묻는 함수
 */
private class AskingResolver(private val archiveName: String, private val ask: (WriteConflict) -> ConflictChoice) : ZipOverlapResolver {

    override fun replacesFile(place: List<String>): Boolean =
        ask(zipWriteConflictOf(place.joinToString("/"), archiveName, WriteConflictKind.FILE)) == ConflictChoice.PROCEED

    // 종류가 엇갈리면 건너뛰기만 할 수 있다([WriteConflictKind.canProceed]) — 답은 확인을 받는 것뿐이다
    override fun skipsKindMismatch(place: List<String>): Boolean {
        ask(zipWriteConflictOf(place.joinToString("/"), archiveName, WriteConflictKind.TYPE_MISMATCH))
        return true
    }
}

/** [path]가 [folder] 자신이거나 그 안쪽이면 true. */
private fun isInside(path: List<String>, folder: List<String>): Boolean = path.size >= folder.size && path.subList(0, folder.size) == folder

/**
 * 원래 이름 [raw]에서 정규화한 세그먼트의 앞 [depth]개 자리를 [destination] 폴더로 바꾼다. 그 뒤의 글자(빈 자리, `.`, `..`, 끝의 '/')는 그대로 둔다.
 * 세그먼트는 [extractionSegmentsOf]와 같은 규칙으로 센다.
 * @param raw 원래 이름. [extractionSegmentsOf]가 [depth]보다 많은 세그먼트를 내는 이름이어야 한다
 * @param depth 바꿀 앞부분의 세그먼트 수
 * @param destination 옮겨 갈 폴더의 이름들(루트부터)
 * @return 옮긴 이름
 */
private fun movedPathOf(raw: String, depth: Int, destination: List<String>): String {
    val tokens = raw.split('/')
    val kept = segmentTokenIndicesOf(tokens)
    return destination.joinToString("") { "$it/" } + tokens.subList(kept[depth], tokens.size).joinToString("/")
}
