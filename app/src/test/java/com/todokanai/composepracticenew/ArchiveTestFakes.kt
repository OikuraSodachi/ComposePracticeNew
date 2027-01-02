package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchiveContents
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NonEmptySet
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.toNonEmptySetOrNull
import com.todokanai.composepracticenew.repository.ArchiveAddRepository
import com.todokanai.composepracticenew.repository.ArchiveContentRepository
import com.todokanai.composepracticenew.repository.ArchiveEditRepository
import com.todokanai.composepracticenew.repository.ArchiveEntryCopyRepository
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver

internal val TEST_LISTING = ArchiveListingId("test-listing")

internal val archiveSelection = ArchiveEntrySelection("/storage/a.zip", TEST_LISTING, ArchiveFolderPath.ROOT, setOf(ArchiveEntryKey.Item(0)).toNonEmptySetOrNull()!!)

internal class RecordingArchiveCopyRepository : ArchiveEntryCopyRepository {
    val calls = mutableListOf<Pair<ArchiveEntrySelection<ArchiveEntryKey>, String>>()

    override suspend fun extractEntries(
        selection: ArchiveEntrySelection<ArchiveEntryKey>,
        destPath: String,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener
    ): IoResult<Unit> {
        calls += selection to destPath
        return IoResult.Done
    }
}

internal class RecordingArchiveAddRepository : ArchiveAddRepository {
    val calls = mutableListOf<Triple<Set<String>, String, ArchiveFolderPath>>()

    override suspend fun addFiles(
        sources: NonEmptySet<String>,
        archivePath: String,
        folderPath: ArchiveFolderPath,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener
    ): IoResult<Unit> {
        calls += Triple(sources, archivePath, folderPath)
        return IoResult.Done
    }
}

internal class RecordingArchiveEditRepository : ArchiveEditRepository {
    val renames = mutableListOf<Triple<ArchiveEntryTarget, String, OnNameTaken>>()

    val deletes = mutableListOf<ArchiveEntrySelection<ArchiveEntryKey>>()

    val moves = mutableListOf<Pair<ArchiveEntrySelection<ArchiveEntryKey.Placed>, ArchiveFolderPath>>()

    override suspend fun rename(target: ArchiveEntryTarget, newName: EntryName, onNameTaken: OnNameTaken, onProgress: ProgressListener): IoResult<Unit> {
        renames += Triple(target, newName.value, onNameTaken)
        return IoResult.Done
    }

    override suspend fun delete(selection: ArchiveEntrySelection<ArchiveEntryKey>, onProgress: ProgressListener): IoResult<Unit> {
        deletes += selection
        return IoResult.Done
    }

    override suspend fun move(
        selection: ArchiveEntrySelection<ArchiveEntryKey.Placed>,
        destination: ArchiveFolderPath,
        resolveConflict: WriteConflictResolver,
        onProgress: ProgressListener,
    ): IoResult<Unit> {
        moves += selection to destination
        return IoResult.Done
    }
}

internal class ViewableArchives : ArchiveContentRepository {
    val viewable = mutableSetOf<String>()

    var contents: suspend (ArchivePasswordProvider) -> IoResult<ArchiveFolder> = { IoResult.Success(ArchiveFolder(emptyList())) }

    val reads = mutableListOf<String>()

    override fun canView(path: String): Boolean = path in viewable

    override suspend fun contentsOf(archivePath: String, askPassword: ArchivePasswordProvider): IoResult<ArchiveContents> {
        reads += archivePath
        return when (val result = contents(askPassword)) {
            is IoResult.Success -> IoResult.Success(ArchiveContents(result.value, TEST_LISTING))
            is IoResult.Failure -> result
        }
    }
}
