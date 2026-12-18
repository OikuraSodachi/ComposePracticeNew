package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.FileNameParts
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase

class ArchiveNaming(
    private val validateArchiveName: (name: String, folder: String, format: ArchiveFormat) -> Set<FileNameError>,
    private val conflictCheckUseCase: ConflictCheckUseCase,
    private val folder: FileNavigatorUseCase,
) {

    val format = ArchiveFormat.ZIP

    fun folderOf(selectedList: List<FileHolderItem>): String? =
        selectedList.firstOrNull()?.path?.let(folder::parentOf)

    fun validateName(targetFolder: String, name: String): Set<FileNameError> =
        validateArchiveName(name, targetFolder, format)

    fun suggestName(selectedList: List<FileHolderItem>): String {
        val first = selectedList.firstOrNull() ?: return ""
        return conflictCheckUseCase.suggestNameBeside(
            siblingPath = first.path,
            baseName = baseNameOf(selectedList, first),
            extension = format.extension,
            folder = folder,
        )
    }

    private fun baseNameOf(selectedList: List<FileHolderItem>, first: FileHolderItem): String {
        val folderName = folder.parentOf(first.path)?.let(folder::displayNameOf).orEmpty()
        return if (selectedList.size > 1 && folderName.isNotEmpty()) folderName else nameWithoutExtension(first)
    }

    private fun nameWithoutExtension(item: FileHolderItem): String =
        if (item.isDirectory) item.name else item.name.substring(0, FileNameParts.baseNameEnd(item.name))
}
