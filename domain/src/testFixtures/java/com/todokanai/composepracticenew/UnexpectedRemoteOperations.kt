package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.RemoteFileMutationRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.WriteConflictResolver

object UnexpectedRemoteTransfers : RemoteFileTransferRepository {
    override suspend fun download(session: RemoteSession, items: List<FileHolderItem>, localDirPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = unexpected("download")
    override suspend fun upload(session: RemoteSession, items: List<FileHolderItem>, remoteDirPath: String, onProgress: ProgressListener) = unexpected("upload")
}

object UnexpectedRemoteMutations : RemoteFileMutationRepository {
    override suspend fun rename(session: RemoteSession, path: String, newName: EntryName) = unexpected("rename")
    override suspend fun delete(session: RemoteSession, items: List<FileHolderItem>, onProgress: ProgressListener) = unexpected("delete")
    override suspend fun makeDirectory(session: RemoteSession, parentPath: String, name: EntryName) = unexpected("makeDirectory")
}

private fun unexpected(function: String): Nothing = throw AssertionError("예상하지 못한 원격 작업: $function")
