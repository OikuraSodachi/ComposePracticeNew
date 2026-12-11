package com.todokanai.composepracticenew.compose.frag

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.ScreenDialogState
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.compose.listview.EntryActionDialogs
import com.todokanai.composepracticenew.viewmodel.ArchiveViewDialogViewModel

/** 압축 파일 내용 보기의 입력·확인용 다이얼로그 열림 상태를 보유한다. 대상은 [com.todokanai.composepracticenew.viewmodel.ArchiveViewViewModel]의 선택이라 플래그만 보관한다. */
class ArchiveViewDialogState : ScreenDialogState() {
    val entryActions = EntryActionDialogs(::beginOpening)

    override fun dismissAll() = entryActions.dismissAll()
}

@Composable
fun rememberArchiveViewDialogState(): ArchiveViewDialogState = rememberScreenDialogState(hiltViewModel<ArchiveViewDialogViewModel>().state)
