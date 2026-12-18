package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.ScreenDialogState
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.BottomButtonDialogViewModel

class BottomButtonDialogState : ScreenDialogState() {
    var compressTarget by mutableStateOf<String?>(null); private set
    val entryActions = EntryActionDialogs(::beginOpening)

    fun openCompress(folder: String) { beginOpening(); compressTarget = folder }
    fun dismissCompress() { compressTarget = null }

    override fun dismissAll() {
        compressTarget = null
        entryActions.dismissAll()
    }
}

@Composable
fun rememberBottomButtonDialogState(): BottomButtonDialogState = rememberScreenDialogState(hiltViewModel<BottomButtonDialogViewModel>().state)
