package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.ArchiveEntrySelection

/**
 * 파일 목록 화면의 선택 모드.
 * 화면별로 가능한 모드는 [LocalSelectMode] / [RemoteSelectMode]로, 확인 버튼을 갖는 모드는 [ConfirmMode]로 타입을 좁혀
 * 해당 화면·함수가 처리할 수 없는 모드 조합을 컴파일 단계에서 배제한다.
 */
sealed interface SelectMode {

    data object Default : LocalSelectMode, RemoteSelectMode

    data object MultiSelect : LocalSelectMode, RemoteSelectMode

    /**
     * 로컬 화면에서 목적지로 이동한 뒤 확인 버튼으로 실행하는 로컬 파일 작업 모드. 실행 전 이름 충돌을 검사한다.
     * @param labelRes 확인 버튼과, 다중 선택에서 이 모드로 들어가는 버튼에 함께 표시할 문자열 리소스. 두 버튼의 문구를 다르게 하려면 진입 버튼에 별도 리소스를 둔다
     */
    sealed class LocalOperation(@StringRes override val labelRes: Int) : LocalSelectMode, SameStorageOperation {
        data object Copy : LocalOperation(R.string.btn_copy)
        data object Move : LocalOperation(R.string.btn_move)
        data object Unzip : LocalOperation(R.string.btn_unzip)
        data object UnzipHere : LocalOperation(R.string.btn_unzip_here)
    }

    data class Download(val pending: List<FileHolderItem>) : LocalTransferMode {
        @StringRes override val labelRes: Int = R.string.btn_download
    }

    data class ArchiveCopy(val selection: ArchiveEntrySelection) : LocalTransferMode {
        @StringRes override val labelRes: Int = R.string.btn_copy_here
    }

    data class Upload(val pending: List<FileHolderItem>) : RemoteSelectMode, TransferMode {
        @StringRes override val labelRes: Int = R.string.btn_upload_confirm
    }
}

sealed interface LocalSelectMode : SelectMode

sealed interface LocalTransferMode : LocalSelectMode, TransferMode

/**
 * 이 모드에서 로컬 항목 [item]을 눌렀을 때 할 일을 정한다. 목록 행과 검색 결과가 같은 규칙을 따르도록 한 곳에 둔다.
 * 기본 모드에서는 모두 열고, 다중 선택 중에는 선택을 토글하며, 목적지 확인 중에는 목적지를 찾아 들어갈 폴더만 연다.
 */
fun LocalSelectMode.clickActionOf(item: FileHolderItem): ItemClickAction = when (this) {
    SelectMode.Default -> ItemClickAction.OPEN
    SelectMode.MultiSelect -> ItemClickAction.TOGGLE
    is SelectMode.LocalOperation, is SelectMode.Download, is SelectMode.ArchiveCopy -> opensFolderOnly(item)
}

sealed interface RemoteSelectMode : SelectMode

/**
 * 이 모드에서 원격 항목 [item]을 눌렀을 때 할 일을 정한다. 다중 선택 중에는 선택을 토글하고, 그 밖에는 폴더만 연다
 * (원격 파일 열기는 먼저 내려받아야 하는 별도 기능이며 지원 범위 밖이다).
 */
fun RemoteSelectMode.clickActionOf(item: FileHolderItem): ItemClickAction = when (this) {
    SelectMode.MultiSelect -> ItemClickAction.TOGGLE
    SelectMode.Default, is SelectMode.Upload -> opensFolderOnly(item)
}

/**
 * 이 모드에서 경로 표시줄을 눌러 다른 폴더로 이동하는지. 로컬·원격 화면이 같은 규칙을 따르도록 한 곳에 둔다.
 * 다중 선택은 지금 폴더 안에서만 하므로 이동하지 않고(#519 — 이동하면 선택이 보이지 않는 폴더의 항목을 담는다), 목적지를 찾는 모드는 이동한다.
 */
val SelectMode.allowsPathBarNavigation: Boolean
    get() = when (this) {
        SelectMode.MultiSelect -> false
        SelectMode.Default, is SelectMode.LocalOperation, is SelectMode.Download, is SelectMode.ArchiveCopy, is SelectMode.Upload -> true
    }

private fun opensFolderOnly(item: FileHolderItem): ItemClickAction =
    if (item.isDirectory) ItemClickAction.OPEN else ItemClickAction.IGNORE

sealed interface ConfirmMode : SelectMode {
    @get:StringRes
    val labelRes: Int
}

sealed interface SameStorageOperation : ConfirmMode

sealed interface TransferMode : ConfirmMode
