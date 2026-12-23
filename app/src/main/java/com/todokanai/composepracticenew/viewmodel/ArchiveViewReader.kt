package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveContents
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.flow.StateFlow

class ArchiveViewReader(
    private val listing: StateFlow<ArchiveListing>,
    private val currentFolderNames: StateFlow<List<String>>,
    private val selection: StateFlow<ArchiveSelection>,
) {

    val contents: ArchiveContents? get() = (listing.value as? ArchiveListing.Loaded)?.contents

    val folderNames: List<String> get() = currentFolderNames.value.toList()

    val selectedKeys: Set<ArchiveEntryKey>? get() = (selection.value as? ArchiveSelection.MultiSelect)?.keys

    fun folderAt(names: List<String>): ArchiveFolder? = contents?.root?.folderAt(names)
}

sealed interface ArchiveListing {
    data object Loading : ArchiveListing

    data class Loaded(val contents: ArchiveContents) : ArchiveListing

    data class Failed(val failure: IoResult.Failure) : ArchiveListing
}
