package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FolderEntryNames
import com.todokanai.composepracticenew.repository.FolderEntryNamesRepository
import kotlinx.coroutines.CompletableDeferred

internal class FakeFolderEntryNamesRepository(var entries: List<FolderEntryNames> = emptyList()) : FolderEntryNamesRepository {

    var hold: CompletableDeferred<Unit>? = null

    override suspend fun folderEntryNames(paths: List<String>): List<FolderEntryNames> {
        hold?.await()
        return entries
    }
}
