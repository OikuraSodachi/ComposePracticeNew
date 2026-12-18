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
