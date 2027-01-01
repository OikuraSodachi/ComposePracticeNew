package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolderPath

internal fun zipDeletePlanOf(infos: List<ArchiveEntryInfo>, folderPath: ArchiveFolderPath, keys: Set<ArchiveEntryKey>): ZipEditPlan {
    val selected = selectedEntryPathsOf(infos, folderPath, keys).keys
    require(selected.isNotEmpty()) { "목록에 없는 키로 항목을 지울 수 없다" }
    return ZipEditPlan(infos.indices.map { if (it in selected) ZipEntryEdit.Remove else ZipEntryEdit.Keep })
}
