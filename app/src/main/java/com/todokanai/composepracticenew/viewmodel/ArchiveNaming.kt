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

    /** 압축 다이얼로그가 만드는 아카이브 형식. 형식을 고르는 화면이 없으므로 ZIP 하나다. */
    val format = ArchiveFormat.ZIP

    /**
     * 압축 파일을 만들 폴더를 정한다. 압축 파일은 첫 항목 옆에 만든다. 다이얼로그를 열 때 한 번 정해 [validateName]과 압축 실행에 함께 넘긴다.
     * @return 첫 항목의 부모 폴더. 항목이 없거나 부모를 정할 수 없으면 null(화면은 압축 메뉴를 두지 않는다)
     */
    fun folderOf(selectedList: List<FileHolderItem>): String? =
        selectedList.firstOrNull()?.path?.let(folder::parentOf)

    /**
     * [targetFolder]에 만들 압축 파일 이름([name]+[format]의 확장자)을 검증한다. 실행 시점의 강제는 UseCase가 한다.
     * @param targetFolder 다이얼로그를 연 때 [folderOf]로 정한 폴더 — 압축 실행에도 같은 값이 넘어간다
     * @return 위반한 규칙의 집합. 비어 있으면 유효하다
     */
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

    /**
     * 항목의 이름에서 확장자를 뗀다. 폴더 이름의 점은 확장자가 아니므로 그대로 둔다.
     * @return 파일은 확장자를 뺀 이름, 폴더는 이름 그대로
     */
    private fun nameWithoutExtension(item: FileHolderItem): String =
        if (item.isDirectory) item.name else item.name.substring(0, FileNameParts.baseNameEnd(item.name))
}
