package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult

/**
 * 내용 보기의 [folderNames] 폴더에서 [keys]로 고른 항목을 지우는 zip4j 고치기를 정한다.
 * 고른 항목은 내용 보기와 같은 판정([selectedEntryPathsOf])으로 찾는다 — 폴더는 그 아래 항목 전체, 루트의 풀 수 없는 경로 항목은 그 항목, 링크는 링크 자신이다.
 * zip4j는 이름이 같은 항목을 모두 지우고 '/'로 끝나는 이름은 그 이름으로 시작하는 항목도 지운다. 그래서 실행한 결과를 실행 전에 그 규칙으로 구해 보고([isolatedResultOf]),
 * 고르지 않은 항목이 지워지면 아무것도 바꾸지 않고 [FailureReason.ArchiveEntriesNotIsolable]로 실패한다.
 * @param infos 압축 파일에 담긴 순서의 항목 목록 정보
 * @param folderNames 고른 항목이 있는 폴더의 이름들(루트부터)
 * @param keys 고른 항목의 키. 비어 있지 않아야 한다
 * @param archiveName 실패 원인에 담을 압축 파일 이름
 * @return 고치기 계획, 또는 압축 파일을 바꾸지 않는 실패
 */
internal fun zipDeletePlanOf(
    infos: List<ArchiveEntryInfo>,
    folderNames: List<String>,
    keys: Set<ArchiveEntryKey>,
    archiveName: String,
): IoResult<ZipEditPlan> {
    val selected = selectedEntryPathsOf(infos, folderNames, keys).keys
    // 키는 같은 목록(식별값을 확인했다)에서 읽었다 — 고른 항목이 없다면 구현 오류다
    require(selected.isNotEmpty()) { "목록에 없는 키로 항목을 지울 수 없다" }
    val steps = listOf(ZipEditStep.Remove(selected.sorted().map { infos[it].path }.distinct()))
    val expected = infos.indices.map { if (it in selected) null else infos[it].path }
    if (isolatedResultOf(steps, infos) != expected) return IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(archiveName))
    return IoResult.Success(ZipEditPlan(steps))
}
