package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult

internal fun zipDeletePlanOf(
    infos: List<ArchiveEntryInfo>,
    folderNames: List<String>,
    keys: Set<ArchiveEntryKey>,
    archiveName: String,
): IoResult<ZipEditPlan> {
    val selected = selectedEntryPathsOf(infos, folderNames, keys).keys
    require(selected.isNotEmpty()) { "목록에 없는 키로 항목을 지울 수 없다" }
    val steps = listOf(ZipEditStep.Remove(selected.sorted().map { infos[it].path }.distinct()))
    val expected = infos.indices.map { if (it in selected) null else infos[it].path }
    if (isolatedResultOf(steps, infos) != expected) return IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(archiveName))
    return IoResult.Success(ZipEditPlan(steps))
}
