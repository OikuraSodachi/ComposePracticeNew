package com.todokanai.composepracticenew.compose.listview

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.viewmodel.SubmittedItem
import com.todokanai.composepracticenew.viewmodel.SubmittedSelection

/**
 * 로컬 화면 하단 버튼이 쓰는 전송 콜백 묶음.
 * @param onConfirmTransfer 전송 확인 콜백 — 선택 초기화는 실제 실행 시점에 coordinator가 담당한다
 */
class LocalTransferActions(
    val onConfirmTransfer: () -> Unit,
    val onEnterUploadMode: () -> Unit,
)

class CompressActions(
    val folderOf: (List<FileHolderItem>) -> String?,
    val onCompress: (SubmittedSelection, folder: String, baseName: String, password: String?) -> Unit,
    val suggestBaseName: (List<FileHolderItem>) -> String,
    val validateName: (folder: String, baseName: String) -> Set<FileNameError>,
)

class RenameActions<T, I>(
    val onSubmitItem: () -> I?,
    val onRename: (I, newName: String) -> Unit,
    val validate: (T, String) -> Set<FileNameError>,
    val onConfirmOverwrite: () -> Unit,
    val onCancelOverwrite: () -> Unit,
)

/**
 * 선택 항목 정보 다이얼로그가 쓰는 표시 값과 콜백 묶음.
 * @param summary 다이얼로그에 표시할 선택 요약을 반환하는 함수(null이면 다이얼로그를 표시하지 않음) — 다이얼로그 호스트에서만 읽는다
 */
class SelectionInfoActions(
    val summary: () -> SelectionSummary?,
    val onShow: (List<FileHolderItem>) -> Unit,
    val onDismiss: () -> Unit,
)
