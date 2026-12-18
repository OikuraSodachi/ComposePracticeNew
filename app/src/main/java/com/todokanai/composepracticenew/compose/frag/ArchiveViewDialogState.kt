package com.todokanai.composepracticenew.compose.frag

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.ScreenDialogState
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.compose.listview.EntryActionDialogs
import com.todokanai.composepracticenew.viewmodel.ArchiveViewDialogViewModel

class ArchiveViewDialogState : ScreenDialogState() {
    val entryActions = EntryActionDialogs(::beginOpening)

    override fun dismissAll() = entryActions.dismissAll()
}

@Composable
fun rememberArchiveViewDialogState(): ArchiveViewDialogState = rememberScreenDialogState(hiltViewModel<ArchiveViewDialogViewModel>().state)
