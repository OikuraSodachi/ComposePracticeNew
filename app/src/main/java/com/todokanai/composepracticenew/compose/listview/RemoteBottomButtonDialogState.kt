package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.ScreenDialogState
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.RemoteBottomButtonDialogViewModel

class RemoteBottomButtonDialogState : ScreenDialogState() {
    val entryActions = EntryActionDialogs(::beginOpening)

    override fun dismissAll() = entryActions.dismissAll()
}

@Composable
fun rememberRemoteBottomButtonDialogState(): RemoteBottomButtonDialogState =
    rememberScreenDialogState(hiltViewModel<RemoteBottomButtonDialogViewModel>().state)
