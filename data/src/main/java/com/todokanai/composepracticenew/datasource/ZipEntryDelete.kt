package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult

/** zip4j는 항목을 이름으로만 고르므로([ZipEditStep.Remove]), 실행한 결과를 실행 전에 그 규칙으로 구해 보고([isolatedResultOf]) 고르지 않은 항목이 지워지면 실패한다. */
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
