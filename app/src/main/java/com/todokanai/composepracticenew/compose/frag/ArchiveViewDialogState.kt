package com.todokanai.composepracticenew.compose.frag

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.ScreenDialogState
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.compose.listview.EntryActionDialogs
import com.todokanai.composepracticenew.viewmodel.ArchiveViewDialogViewModel

/** 압축 파일 내용 보기의 입력·확인용 다이얼로그 열림 상태를 보유한다. 대상은 [com.todokanai.composepracticenew.viewmodel.ArchiveViewViewModel]의 선택이라 플래그만 보관한다. */
class ArchiveViewDialogState : ScreenDialogState() {
    /** 고른 항목의 이름 변경·삭제 다이얼로그 열림 상태. */
    val entryActions = EntryActionDialogs(::beginOpening)

    override fun dismissAll() = entryActions.dismissAll()
}

/** 현재 화면의 [ArchiveViewDialogState]를 반환한다. 유지·닫힘 규칙은 [rememberScreenDialogState]를 따른다. */
@Composable
fun rememberArchiveViewDialogState(): ArchiveViewDialogState = rememberScreenDialogState(hiltViewModel<ArchiveViewDialogViewModel>().state)
