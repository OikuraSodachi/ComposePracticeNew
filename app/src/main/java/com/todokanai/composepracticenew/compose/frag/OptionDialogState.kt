package com.todokanai.composepracticenew.compose.frag

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.ScreenDialogState
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.OptionDialogViewModel

class OptionDialogState : ScreenDialogState() {
    /** 열린 새 폴더 다이얼로그가 폴더를 만들 대상 폴더. null이면 닫혀 있다. 열 때 정해, 검증과 실행이 같은 폴더를 쓴다. */
    var newFolderTarget by mutableStateOf<String?>(null); private set
    var sortDialog by mutableStateOf(false); private set

    fun openNewFolder(target: String) { beginOpening(); newFolderTarget = target }
    fun dismissNewFolder() { newFolderTarget = null }

    fun openSort()    { beginOpening(); sortDialog = true }
    fun dismissSort() { sortDialog = false }

    override fun dismissAll() {
        newFolderTarget = null
        sortDialog = false
    }
}

@Composable
fun rememberOptionDialogState(): OptionDialogState = rememberScreenDialogState(hiltViewModel<OptionDialogViewModel>().state)
